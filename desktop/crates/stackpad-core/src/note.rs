//! Notes and folders as the app handles them.

use serde::{Deserialize, Serialize};

use crate::block::Block;

/// A note: an ordered list of blocks plus its organization (folder, tags, color, trash, archive).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Note {
    pub id: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub blocks: Vec<Block>,
    #[serde(default)]
    pub pinned: bool,
    #[serde(default)]
    pub created_at: i64,
    #[serde(default)]
    pub updated_at: i64,
    #[serde(default)]
    pub folder_id: Option<String>,
    #[serde(default)]
    pub tags: Vec<String>,
    /// Index into the note color palette; 0 means no color.
    #[serde(default)]
    pub color: i32,
    /// When the note was moved to the trash (milliseconds since the epoch), or `None`.
    #[serde(default)]
    pub trashed_at: Option<i64>,
    #[serde(default)]
    pub locked: bool,
    #[serde(default)]
    pub archived: bool,
}

impl Note {
    /// Every media file the note's blocks keep on disk, without repeats.
    pub fn media_file_names(&self) -> Vec<String> {
        let mut names: Vec<String> = Vec::new();
        for name in self.blocks.iter().flat_map(Block::media_file_names) {
            if !names.contains(&name) {
                names.push(name);
            }
        }
        names
    }

    pub fn is_trashed(&self) -> bool {
        self.trashed_at.is_some()
    }
}

/// A folder notes can be filed in.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Folder {
    pub id: String,
    pub name: String,
    #[serde(default)]
    pub created_at: i64,
    /// When the folder was last renamed. Older backups do not have it (0).
    #[serde(default)]
    pub updated_at: i64,
}

/// What the note list shows for a note: no blocks, only a text preview.
#[derive(Debug, Clone, PartialEq)]
pub struct NoteSummary {
    pub id: String,
    pub title: String,
    pub preview: String,
    pub pinned: bool,
    pub created_at: i64,
    pub updated_at: i64,
    pub folder_id: Option<String>,
    pub tags: Vec<String>,
    pub color: i32,
    pub trashed_at: Option<i64>,
    pub locked: bool,
    pub archived: bool,
}

/// An earlier state of a note, as shown in the history list.
#[derive(Debug, Clone, PartialEq)]
pub struct NoteVersion {
    pub id: i64,
    pub saved_at: i64,
    pub title: String,
    pub blocks: Vec<Block>,
}
