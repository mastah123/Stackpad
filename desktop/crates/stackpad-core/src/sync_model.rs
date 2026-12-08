//! What two devices compare when they sync: one small entry per note and per folder.

use std::time::Duration;

/// How long a deletion is remembered so it can still reach a device that was offline.
pub const TOMBSTONE_RETENTION_DAYS: i64 = 90;
const DAY_MS: i64 = Duration::from_secs(24 * 60 * 60).as_millis() as i64;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum EntryKind {
    Note,
    Folder,
}

impl EntryKind {
    /// The spelling used in the database and on the wire.
    pub fn as_str(self) -> &'static str {
        match self {
            EntryKind::Note => "note",
            EntryKind::Folder => "folder",
        }
    }

    pub fn parse(text: &str) -> Option<EntryKind> {
        match text {
            "note" => Some(EntryKind::Note),
            "folder" => Some(EntryKind::Folder),
            _ => None,
        }
    }
}

/// One note or folder as a device knows it. A deleted one has `deleted` set and `updated_at` is
/// the time of the deletion.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Entry<'a> {
    pub kind: EntryKind,
    pub id: &'a str,
    pub updated_at: i64,
    pub deleted: bool,
}

/// The oldest deletion time still worth keeping at `now`.
pub fn tombstone_cutoff(now: i64) -> i64 {
    now - TOMBSTONE_RETENTION_DAYS * DAY_MS
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn kinds_round_trip() {
        for kind in [EntryKind::Note, EntryKind::Folder] {
            assert_eq!(EntryKind::parse(kind.as_str()), Some(kind));
        }
        assert_eq!(EntryKind::parse("x"), None);
    }

    #[test]
    fn cutoff_is_ninety_days_back() {
        assert_eq!(tombstone_cutoff(90 * DAY_MS + 5), 5);
    }
}
