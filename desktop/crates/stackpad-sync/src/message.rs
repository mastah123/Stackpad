//! The messages two devices exchange during a sync, as JSON.

use serde::{Deserialize, Serialize};
use stackpad_core::sync_model::{Entry, EntryKind};
use stackpad_core::{Folder, Note};

pub const PROTOCOL_VERSION: u32 = 1;

/// A note, folder or deletion as listed in a manifest.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ManifestEntry {
    pub kind: String,
    pub id: String,
    pub updated_at: i64,
    pub deleted: bool,
}

impl ManifestEntry {
    pub fn new(entry: &Entry) -> Self {
        ManifestEntry {
            kind: entry.kind.as_str().to_string(),
            id: entry.id.to_string(),
            updated_at: entry.updated_at,
            deleted: entry.deleted,
        }
    }

    /// `None` when the kind is not one this version knows (such entries are ignored).
    pub fn as_entry(&self) -> Option<Entry<'_>> {
        Some(Entry {
            kind: EntryKind::parse(&self.kind)?,
            id: &self.id,
            updated_at: self.updated_at,
            deleted: self.deleted,
        })
    }
}

/// First message each side sends.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Hello {
    pub protocol: u32,
    pub device_id: String,
    pub device_name: String,
    /// The sender's clock when this was sent.
    pub now: i64,
}

/// Everything a device has, without content.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Manifest {
    pub entries: Vec<ManifestEntry>,
}

/// A request for the content of these notes and folders.
#[derive(Debug, Clone, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Want {
    pub notes: Vec<String>,
    pub folders: Vec<String>,
}

/// Content sent in answer to a `Want`, plus deletions the receiver must apply.
#[derive(Debug, Clone, PartialEq, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Payload {
    pub notes: Vec<Note>,
    pub folders: Vec<Folder>,
    pub deletions: Vec<Deletion>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Deletion {
    pub kind: String,
    pub id: String,
    pub deleted_at: i64,
}

/// Why a sync stopped, shown to the user.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Failure {
    pub reason: String,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn manifest_entries_round_trip() {
        let entry = Entry {
            kind: EntryKind::Folder,
            id: "f1",
            updated_at: 7,
            deleted: true,
        };
        let wire = ManifestEntry::new(&entry);
        let json = serde_json::to_string(&wire).unwrap();
        assert_eq!(
            json,
            r#"{"kind":"folder","id":"f1","updatedAt":7,"deleted":true}"#
        );
        let back: ManifestEntry = serde_json::from_str(&json).unwrap();
        assert_eq!(back.as_entry(), Some(entry));
    }

    #[test]
    fn unknown_kinds_are_ignored() {
        let wire = ManifestEntry {
            kind: "sticker".into(),
            id: "x".into(),
            updated_at: 1,
            deleted: false,
        };
        assert_eq!(wire.as_entry(), None);
    }

    #[test]
    fn empty_payload_is_valid_json() {
        let json = serde_json::to_string(&Payload::default()).unwrap();
        assert_eq!(json, r#"{"notes":[],"folders":[],"deletions":[]}"#);
    }
}
