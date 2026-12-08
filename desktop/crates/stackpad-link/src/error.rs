//! Everything that can stop a pairing or a sync.

use std::fmt;

#[derive(Debug)]
pub enum LinkError {
    Io(std::io::Error),
    Json(serde_json::Error),
    Store(stackpad_store::Error),
    /// The secure connection could not be set up or was refused.
    Tls(String),
    /// The other side sent something this version does not expect.
    Protocol(String),
    /// The other side stopped the sync and said why.
    Peer(String),
    /// This side stopped the sync (not paired, wrong code, clocks too far apart...).
    Refused(String),
}

pub type Result<T> = std::result::Result<T, LinkError>;

impl fmt::Display for LinkError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            LinkError::Io(e) => write!(f, "connection problem: {e}"),
            LinkError::Json(e) => write!(f, "unreadable message: {e}"),
            LinkError::Store(e) => write!(f, "storage problem: {e}"),
            LinkError::Tls(e) => write!(f, "secure connection failed: {e}"),
            LinkError::Protocol(e) => write!(f, "unexpected message: {e}"),
            LinkError::Peer(e) => write!(f, "the other device stopped the sync: {e}"),
            LinkError::Refused(e) => write!(f, "{e}"),
        }
    }
}

impl std::error::Error for LinkError {}

impl From<std::io::Error> for LinkError {
    fn from(e: std::io::Error) -> Self {
        LinkError::Io(e)
    }
}
impl From<serde_json::Error> for LinkError {
    fn from(e: serde_json::Error) -> Self {
        LinkError::Json(e)
    }
}
impl From<stackpad_store::Error> for LinkError {
    fn from(e: stackpad_store::Error) -> Self {
        LinkError::Store(e)
    }
}
