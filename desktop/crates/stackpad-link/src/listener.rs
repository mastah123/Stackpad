//! The PC side of pairing and syncing: listens for phones and runs the session for each.

use std::net::{SocketAddr, TcpListener};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::Sender;
use std::sync::{Arc, Mutex, MutexGuard};
use std::thread::{self, JoinHandle};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use stackpad_store::Store;

use crate::error::Result;
use crate::identity::Identity;
use crate::media::MediaDir;
use crate::net;
use crate::payload::PairingPayload;
use crate::peers::PeerBook;
use crate::random;
use crate::session::{self, Outcome};
use crate::tls;
use crate::token::PairingToken;

/// What the app window is told about.
#[derive(Debug)]
pub enum SyncEvent {
    /// A phone paired (its name).
    Paired(String),
    /// A sync finished.
    Synced(Outcome),
    /// A connection ended without syncing, with the reason to show.
    Failed(String),
}

/// Everything a sync needs, shared between the window and the listener.
pub struct SyncHost {
    pub identity: Identity,
    pub store: Arc<Mutex<Store>>,
    pub media: Arc<Mutex<Box<dyn MediaDir + Send>>>,
    pub peers: Arc<Mutex<PeerBook>>,
    /// Where the paired list is saved after every change.
    pub peers_path: PathBuf,
    offer: Mutex<Option<PairingToken>>,
}

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn locked<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
}

impl SyncHost {
    pub fn new(
        identity: Identity,
        store: Arc<Mutex<Store>>,
        media: Box<dyn MediaDir + Send>,
        peers: PeerBook,
        peers_path: PathBuf,
    ) -> Self {
        SyncHost {
            identity,
            store,
            media: Arc::new(Mutex::new(media)),
            peers: Arc::new(Mutex::new(peers)),
            peers_path,
            offer: Mutex::new(None),
        }
    }

    /// Makes a new pairing code (replacing any earlier one) for the QR picture.
    pub fn new_pairing_offer(&self, port: u16) -> PairingPayload {
        let token = random::pairing_token(now_ms());
        let payload = PairingPayload::new(
            self.identity.device_id.clone(),
            self.identity.device_name.clone(),
            net::local_addresses(),
            port,
            self.identity.fingerprint(),
            token.value().to_string(),
            token.expires_at(),
        );
        *locked(&self.offer) = Some(token);
        payload
    }

    /// Withdraws the pairing code (when the QR window closes).
    pub fn cancel_pairing_offer(&self) {
        *locked(&self.offer) = None;
    }

    /// Starts listening on `port` (0 picks a free one). Phones can connect until the returned
    /// listener is stopped or dropped.
    pub fn listen(self: &Arc<Self>, port: u16, events: Sender<SyncEvent>) -> Result<Listener> {
        let tcp = TcpListener::bind(("0.0.0.0", port))?;
        tcp.set_nonblocking(true)?;
        let address = tcp.local_addr()?;
        let config = tls::server_config(&self.identity)?;
        let stop = Arc::new(AtomicBool::new(false));
        let host = Arc::clone(self);
        let flag = Arc::clone(&stop);
        let handle = thread::spawn(move || {
            while !flag.load(Ordering::Relaxed) {
                match tcp.accept() {
                    Ok((stream, _)) => {
                        // Back to blocking reads with timeouts for the session.
                        let _ = stream.set_nonblocking(false);
                        let event = match tls::accept(stream, config.clone()) {
                            Ok((mut secure, fingerprint)) => {
                                host.run_session(&mut secure, &fingerprint)
                            }
                            Err(error) => Err(error),
                        };
                        let _ = events.send(match event {
                            Ok(events) => events,
                            Err(error) => SyncEvent::Failed(error.to_string()),
                        });
                    }
                    Err(e) if e.kind() == std::io::ErrorKind::WouldBlock => {
                        thread::sleep(Duration::from_millis(100));
                    }
                    Err(_) => thread::sleep(Duration::from_millis(500)),
                }
            }
        });
        Ok(Listener {
            address,
            stop,
            handle: Some(handle),
        })
    }

    fn run_session<S: std::io::Read + std::io::Write>(
        &self,
        stream: &mut S,
        fingerprint: &str,
    ) -> Result<SyncEvent> {
        let mut store = locked(&self.store);
        let mut media = locked(&self.media);
        let mut peers = locked(&self.peers);
        let mut offer = locked(&self.offer);
        let was_known = peers.find_by_fingerprint(fingerprint).is_some();
        let outcome = session::serve(
            stream,
            &mut store,
            &mut **media,
            &self.identity,
            fingerprint,
            &mut peers,
            offer.as_mut(),
            &now_ms,
        )?;
        peers.set_last_sync(&outcome.peer_device_id, outcome.finished_at);
        peers.save(&self.peers_path)?;
        if !was_known {
            *offer = None;
        }
        Ok(if was_known {
            SyncEvent::Synced(outcome)
        } else {
            SyncEvent::Paired(outcome.peer_name.clone())
        })
    }
}

/// A running listener. Dropping it stops listening.
pub struct Listener {
    address: SocketAddr,
    stop: Arc<AtomicBool>,
    handle: Option<JoinHandle<()>>,
}

impl Listener {
    pub fn port(&self) -> u16 {
        self.address.port()
    }

    pub fn stop(mut self) {
        self.shut_down();
    }

    fn shut_down(&mut self) {
        self.stop.store(true, Ordering::Relaxed);
        if let Some(handle) = self.handle.take() {
            let _ = handle.join();
        }
    }
}

impl Drop for Listener {
    fn drop(&mut self) {
        self.shut_down();
    }
}
