//! One sync between two connected devices, over any byte stream.
//!
//! The device that connected (`run_initiator`) does all the planning, so both sides always agree:
//!
//! 1. Optional pairing: `Pair` (code from the QR) and `Paired`.
//! 2. `Hello` both ways (protocol, ids, clocks).
//! 3. The server sends its `Manifest`; the client makes the plan and sends `Plan` (what it wants).
//! 4. The server answers with `Content`; the client sends `Push` (its content and deletions).
//! 5. Missing media is asked for and sent, whole files, in both directions.
//! 6. `Done` both ways; each side applies what it received. Nothing is applied before all media
//!    has arrived, and a sync that stops halfway can simply be run again.

use std::collections::{BTreeSet, HashMap};
use std::io::{Read, Write};

use stackpad_core::backup::is_safe_media_name;
use stackpad_core::sync_model::{Entry, EntryKind};
use stackpad_store::Store;
use stackpad_sync::clock;
use stackpad_sync::message::{
    Deletion, Failure, Hello, Manifest, ManifestEntry, PROTOCOL_VERSION, Payload, Want,
};
use stackpad_sync::plan::{Action, Context, plan};

use crate::error::{LinkError, Result};
use crate::framing::{MAX_FRAME, read_frame, write_frame};
use crate::identity::Identity;
use crate::media::MediaDir;
use crate::peers::{PairedPeer, PeerBook};
use crate::token::PairingToken;
use crate::wire::Frame;

/// What a finished sync did.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Outcome {
    pub peer_device_id: String,
    pub peer_name: String,
    /// Notes and folders received.
    pub received: usize,
    /// Notes and folders sent.
    pub sent: usize,
    /// Notes and folders deleted here because the other side deleted them.
    pub deleted_here: usize,
    /// When the sync finished, on this device's clock. Store it as the last sync time.
    pub finished_at: i64,
}

pub struct InitiatorOptions<'a> {
    /// The code from the QR when pairing for the first time.
    pub pairing_token: Option<&'a str>,
    /// The device id this connection must reach (from the QR or the pairing list).
    pub expect_peer: Option<&'a str>,
    /// When these two devices last finished a sync, on our clock.
    pub last_sync_at: Option<i64>,
}

fn send<W: Write>(stream: &mut W, frame: &Frame) -> Result<()> {
    write_frame(stream, &serde_json::to_vec(frame)?)?;
    stream.flush()?;
    Ok(())
}

fn receive<R: Read>(stream: &mut R) -> Result<Frame> {
    match serde_json::from_slice(&read_frame(stream)?)? {
        Frame::Failure(failure) => Err(LinkError::Peer(failure.reason)),
        frame => Ok(frame),
    }
}

/// Tells the other side why we stop (best effort) and returns the error to give up with.
fn refuse<W: Write>(stream: &mut W, reason: &str) -> LinkError {
    let _ = send(
        stream,
        &Frame::Failure(Failure {
            reason: reason.to_string(),
        }),
    );
    LinkError::Refused(reason.to_string())
}

fn unexpected(wanted: &str) -> LinkError {
    LinkError::Protocol(format!("expected {wanted}"))
}

fn hello(me: &Identity, now: i64) -> Frame {
    Frame::Hello(Hello {
        protocol: PROTOCOL_VERSION,
        device_id: me.device_id.clone(),
        device_name: me.device_name.clone(),
        now,
    })
}

fn check_protocol<W: Write>(stream: &mut W, peer: &Hello) -> Result<()> {
    if peer.protocol != PROTOCOL_VERSION {
        return Err(refuse(
            stream,
            "the two apps use different sync versions; update both",
        ));
    }
    Ok(())
}

// ---------------------------------------------------------------- media

/// Media files the notes in `payload` use that this device does not have.
fn missing_media(payload: &Payload, media: &dyn MediaDir) -> Vec<String> {
    let mut names = BTreeSet::new();
    for note in &payload.notes {
        for name in note.media_file_names() {
            if is_safe_media_name(&name) && !media.has(&name) {
                names.insert(name);
            }
        }
    }
    names.into_iter().collect()
}

/// Sends the wanted files this device has (files over the size limit are left out).
fn send_media<S: Write>(stream: &mut S, media: &dyn MediaDir, wanted: &[String]) -> Result<()> {
    let mut names = Vec::new();
    let mut contents = Vec::new();
    for name in wanted {
        if !is_safe_media_name(name) || !media.has(name) {
            continue;
        }
        let Ok(bytes) = media.read(name) else {
            continue;
        };
        if bytes.len() > MAX_FRAME {
            continue;
        }
        names.push(name.clone());
        contents.push(bytes);
    }
    send(stream, &Frame::MediaFiles { names })?;
    for bytes in contents {
        write_frame(stream, &bytes)?;
    }
    stream.flush()?;
    Ok(())
}

/// Stores the files that follow. A file that was not asked for, has an unsafe name or already
/// exists is read and thrown away: existing media is never overwritten.
fn receive_media<S: Read>(
    stream: &mut S,
    media: &mut dyn MediaDir,
    requested: &[String],
) -> Result<()> {
    let Frame::MediaFiles { names } = receive(stream)? else {
        return Err(unexpected("media files"));
    };
    for name in names {
        let bytes = read_frame(stream)?;
        if requested.contains(&name) && is_safe_media_name(&name) && !media.has(&name) {
            media.write(&name, &bytes)?;
        }
    }
    Ok(())
}

// ---------------------------------------------------------------- applying

fn apply(
    store: &mut Store,
    payload: &Payload,
    keep: &dyn Fn(&str) -> bool,
    now: i64,
) -> Result<(usize, usize)> {
    let mut received = 0;
    for folder in &payload.folders {
        store.apply_pulled_folder(folder)?;
        received += 1;
    }
    for note in &payload.notes {
        store.apply_pulled_note(note, keep(&note.id), now)?;
        received += 1;
    }
    let mut deleted = 0;
    for deletion in &payload.deletions {
        if let Some(kind) = EntryKind::parse(&deletion.kind) {
            store.apply_deletion(kind, &deletion.id, deletion.deleted_at)?;
            deleted += 1;
        }
    }
    Ok((received, deleted))
}

fn content_for(store: &Store, want: &Want) -> Result<Payload> {
    Ok(Payload {
        notes: store.notes_by_ids(&want.notes)?,
        folders: store.folders_by_ids(&want.folders)?,
        deletions: Vec::new(),
    })
}

// ---------------------------------------------------------------- client

/// Runs a sync as the device that connected.
pub fn run_initiator<S: Read + Write>(
    stream: &mut S,
    store: &mut Store,
    media: &mut dyn MediaDir,
    me: &Identity,
    options: &InitiatorOptions<'_>,
    clock_now: &dyn Fn() -> i64,
) -> Result<Outcome> {
    if let Some(token) = options.pairing_token {
        send(
            stream,
            &Frame::Pair {
                token: token.to_string(),
                device_id: me.device_id.clone(),
                device_name: me.device_name.clone(),
            },
        )?;
        let Frame::Paired = receive(stream)? else {
            return Err(unexpected("pairing confirmation"));
        };
    }

    let sent_at = clock_now();
    send(stream, &hello(me, sent_at))?;
    let Frame::Hello(peer) = receive(stream)? else {
        return Err(unexpected("hello"));
    };
    let received_at = clock_now();
    check_protocol(stream, &peer)?;
    if options
        .expect_peer
        .is_some_and(|expected| expected != peer.device_id)
    {
        return Err(refuse(stream, "this is not the device that was paired"));
    }
    let offset = clock::offset(sent_at, peer.now, received_at);
    if !clock::is_acceptable(offset) {
        return Err(refuse(
            stream,
            "the clocks of the two devices differ by more than 5 minutes; set the time automatically on both",
        ));
    }

    let Frame::Manifest(manifest) = receive(stream)? else {
        return Err(unexpected("manifest"));
    };
    let peer_entries: Vec<Entry<'_>> = manifest
        .entries
        .iter()
        .filter_map(ManifestEntry::as_entry)
        .collect();
    let local = store.sync_entries()?;
    let local_entries: Vec<Entry<'_>> = local.iter().map(|e| e.as_entry()).collect();
    let steps = plan(
        &local_entries,
        &peer_entries,
        &Context {
            last_sync_at: options.last_sync_at,
            peer_clock_offset_ms: offset,
            local_device: &me.device_id,
            peer_device: &peer.device_id,
        },
    );
    let deleted_at = |entries: &[Entry<'_>], kind: EntryKind, id: &str| {
        entries
            .iter()
            .find(|e| e.kind == kind && e.id == id && e.deleted)
            .map_or(0, |e| e.updated_at)
    };

    let mut want = Want::default();
    let mut push = Want::default();
    let mut both_changed = Vec::new();
    let mut keep_here: HashMap<String, bool> = HashMap::new();
    let mut delete_there = Vec::new();
    let mut delete_here = Vec::new();
    for step in &steps {
        match (step.action, step.kind) {
            (Action::Pull, EntryKind::Note) => {
                want.notes.push(step.id.clone());
                keep_here.insert(step.id.clone(), step.keep_local_version);
            }
            (Action::Pull, EntryKind::Folder) => want.folders.push(step.id.clone()),
            (Action::Push, EntryKind::Note) => {
                push.notes.push(step.id.clone());
                if step.keep_local_version {
                    both_changed.push(step.id.clone());
                }
            }
            (Action::Push, EntryKind::Folder) => push.folders.push(step.id.clone()),
            (Action::DeletePeer, kind) => delete_there.push(Deletion {
                kind: kind.as_str().to_string(),
                id: step.id.clone(),
                deleted_at: deleted_at(&local_entries, kind, &step.id),
            }),
            (Action::DeleteLocal, kind) => delete_here.push(Deletion {
                kind: kind.as_str().to_string(),
                id: step.id.clone(),
                deleted_at: deleted_at(&peer_entries, kind, &step.id),
            }),
        }
    }

    send(stream, &Frame::Plan(want))?;
    let Frame::Content(incoming) = receive(stream)? else {
        return Err(unexpected("content"));
    };
    let mut outgoing = content_for(store, &push)?;
    outgoing.deletions = delete_there;
    let sent = outgoing.notes.len() + outgoing.folders.len();
    send(
        stream,
        &Frame::Push {
            payload: outgoing,
            both_changed,
        },
    )?;

    let needed = missing_media(&incoming, media);
    send(
        stream,
        &Frame::MediaWant {
            names: needed.clone(),
        },
    )?;
    receive_media(stream, media, &needed)?;
    let Frame::MediaWant { names } = receive(stream)? else {
        return Err(unexpected("media request"));
    };
    send_media(stream, media, &names)?;

    send(stream, &Frame::Done)?;
    let Frame::Done = receive(stream)? else {
        return Err(unexpected("done"));
    };

    let now = clock_now();
    let mut incoming = incoming;
    incoming.deletions = delete_here;
    let (received, deleted_here) = apply(
        store,
        &incoming,
        &|id| keep_here.get(id).copied().unwrap_or(false),
        now,
    )?;
    Ok(Outcome {
        peer_device_id: peer.device_id,
        peer_name: peer.device_name,
        received,
        sent,
        deleted_here,
        finished_at: clock_now(),
    })
}

// ---------------------------------------------------------------- server

/// Answers a sync as the device that was connected to. `peer_fingerprint` is the certificate the
/// other side presented. A device not in `peers` must start with a valid pairing code (`offer`);
/// it is then added to `peers`, which the caller saves.
#[allow(clippy::too_many_arguments)]
pub fn serve<S: Read + Write>(
    stream: &mut S,
    store: &mut Store,
    media: &mut dyn MediaDir,
    me: &Identity,
    peer_fingerprint: &str,
    peers: &mut PeerBook,
    offer: Option<&mut PairingToken>,
    clock_now: &dyn Fn() -> i64,
) -> Result<Outcome> {
    let first = receive(stream)?;
    let (peer, pairing_id) = match first {
        Frame::Pair {
            token,
            device_id,
            device_name,
        } => {
            let accepted = offer.is_some_and(|offer| offer.consume(&token, clock_now()));
            if !accepted {
                return Err(refuse(stream, "the pairing code is wrong or has expired"));
            }
            peers.add(PairedPeer {
                device_id: device_id.clone(),
                name: device_name,
                fingerprint: peer_fingerprint.to_string(),
                paired_at: clock_now(),
                last_sync_at: None,
            });
            send(stream, &Frame::Paired)?;
            let Frame::Hello(peer) = receive(stream)? else {
                return Err(unexpected("hello"));
            };
            (peer, Some(device_id))
        }
        Frame::Hello(peer) => (peer, None),
        _ => return Err(unexpected("hello or pairing")),
    };
    check_protocol(stream, &peer)?;
    let known_id = match &pairing_id {
        Some(id) => Some(id.clone()),
        None => peers
            .find_by_fingerprint(peer_fingerprint)
            .map(|p| p.device_id.clone()),
    };
    if known_id.as_deref() != Some(peer.device_id.as_str()) {
        return Err(refuse(
            stream,
            "this device is not paired; scan the QR code again",
        ));
    }

    send(stream, &hello(me, clock_now()))?;
    let entries = store
        .sync_entries()?
        .iter()
        .map(|entry| ManifestEntry::new(&entry.as_entry()))
        .collect();
    send(stream, &Frame::Manifest(Manifest { entries }))?;

    let Frame::Plan(want) = receive(stream)? else {
        return Err(unexpected("plan"));
    };
    send(stream, &Frame::Content(content_for(store, &want)?))?;
    let Frame::Push {
        payload,
        both_changed,
    } = receive(stream)?
    else {
        return Err(unexpected("push"));
    };

    let Frame::MediaWant { names } = receive(stream)? else {
        return Err(unexpected("media request"));
    };
    send_media(stream, media, &names)?;
    let needed = missing_media(&payload, media);
    send(
        stream,
        &Frame::MediaWant {
            names: needed.clone(),
        },
    )?;
    receive_media(stream, media, &needed)?;

    let Frame::Done = receive(stream)? else {
        return Err(unexpected("done"));
    };
    let (received, deleted_here) = apply(
        store,
        &payload,
        &|id| both_changed.iter().any(|changed| changed == id),
        clock_now(),
    )?;
    send(stream, &Frame::Done)?;
    Ok(Outcome {
        peer_device_id: peer.device_id.clone(),
        peer_name: peer.device_name,
        received,
        sent: want.notes.len() + want.folders.len(),
        deleted_here,
        finished_at: clock_now(),
    })
}
