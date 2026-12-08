//! The backup file (`backup.json` inside the phone's backup zip). The sync code sends notes in the
//! same shape, so backup, sync and the desktop store share one format.

use std::fmt;

use serde::{Deserialize, Serialize};

use crate::block::Block;
use crate::note::{Folder, Note};

/// The newest `formatVersion` this code writes. Older and newer versions are read as long as the
/// fields it knows are present; unknown fields are ignored.
pub const FORMAT_VERSION: i32 = 1;

pub type BackupFolder = Folder;
pub type BackupNote = Note;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupFile {
    pub format_version: i32,
    #[serde(default)]
    pub app_version: String,
    #[serde(default)]
    pub created_at: i64,
    #[serde(default)]
    pub folders: Vec<BackupFolder>,
    #[serde(default)]
    pub notes: Vec<BackupNote>,
}

/// Why a backup could not be read.
#[derive(Debug)]
pub enum BackupError {
    /// The text is not JSON, or not in the backup shape.
    NotABackup(serde_json::Error),
}

impl fmt::Display for BackupError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            BackupError::NotABackup(e) => write!(f, "not a Stackpad backup: {e}"),
        }
    }
}

impl std::error::Error for BackupError {}

impl BackupFile {
    pub fn parse(json: &str) -> Result<Self, BackupError> {
        serde_json::from_str(json).map_err(BackupError::NotABackup)
    }

    pub fn to_json(&self) -> String {
        serde_json::to_string(self).expect("a backup always serializes")
    }
}

/// Decodes a note's blocks the way the phone does: anything unreadable gives an empty list.
pub fn decode_blocks(raw: &str) -> Vec<Block> {
    serde_json::from_str(raw).unwrap_or_default()
}

/// Encodes blocks as the JSON array the phone stores in its database.
pub fn encode_blocks(blocks: &[Block]) -> String {
    serde_json::to_string(blocks).expect("blocks always serialize")
}

/// The longest media file name accepted from a backup or a peer.
const MAX_MEDIA_NAME_LENGTH: usize = 100;

/// True when `version` is a backup version this code can read.
pub fn is_supported_version(version: i32) -> bool {
    (1..=FORMAT_VERSION).contains(&version)
}

/// Only plain file names are accepted (letters, digits, dot, underscore, dash; no leading dot or
/// `..`), so a name from a backup or a peer can never write outside the media folder. Same rule as
/// the phone's `BackupRules.isSafeMediaName`.
pub fn is_safe_media_name(name: &str) -> bool {
    let mut chars = name.chars();
    let starts_well = chars.next().is_some_and(|c| c.is_ascii_alphanumeric());
    starts_well
        && name.len() <= MAX_MEDIA_NAME_LENGTH
        && !name.contains("..")
        && name
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-'))
}

/// Counts shown to the user after a restore.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct RestoreSummary {
    pub added: usize,
    pub updated: usize,
    pub skipped: usize,
}

/// What to do with a note from a backup.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MergeDecision {
    Add,
    Replace,
    Skip,
}

/// A note is added when it is new, replaces the local copy only when the backup's version is
/// strictly newer, and is otherwise skipped, so restoring never overwrites newer local edits.
pub fn decide(existing_updated_at: Option<i64>, incoming_updated_at: i64) -> MergeDecision {
    match existing_updated_at {
        None => MergeDecision::Add,
        Some(existing) if incoming_updated_at > existing => MergeDecision::Replace,
        Some(_) => MergeDecision::Skip,
    }
}
