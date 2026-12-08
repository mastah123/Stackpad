//! The messages of one connection. Each is one JSON frame, except media files (raw bytes).

use serde::{Deserialize, Serialize};
use stackpad_sync::message::{Failure, Hello, Manifest, Payload, Want};

#[derive(Debug, Serialize, Deserialize)]
#[serde(
    tag = "type",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum Frame {
    /// First message when pairing: proves the QR code was seen.
    Pair {
        token: String,
        device_id: String,
        device_name: String,
    },
    Paired,
    Hello(Hello),
    Manifest(Manifest),
    /// What the sender wants the other side to send.
    Plan(Want),
    Content(Payload),
    /// Content for the receiver; `both_changed` lists notes that were also edited on the
    /// receiver's side (it keeps its copy as a version).
    Push {
        payload: Payload,
        both_changed: Vec<String>,
    },
    MediaWant {
        names: Vec<String>,
    },
    /// Which of the wanted files follow, as raw frames in this order.
    MediaFiles {
        names: Vec<String>,
    },
    Done,
    Failure(Failure),
}
