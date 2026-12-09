//! Stackpad device link: pairing, certificates, the secure connection and one sync session
//! between two devices. The session works over any byte stream, so it is tested without a network
//! and then again over real TLS on the loopback address.

pub mod error;
pub mod fingerprint;
pub mod framing;
pub mod identity;
pub mod listener;
pub mod media;
pub mod net;
pub mod payload;
pub mod peers;
pub mod qr;
pub mod random;
pub mod session;
pub mod tls;
pub mod token;
pub mod wire;

pub use error::{LinkError, Result};
pub use identity::Identity;
pub use listener::{Listener, SyncEvent, SyncHost};
pub use media::{DirMedia, MediaDir, MemoryMedia};
pub use payload::PairingPayload;
pub use peers::{PairedPeer, PeerBook};
pub use session::{InitiatorOptions, Outcome, run_initiator, serve};
pub use token::PairingToken;
