//! Plain text of blocks and notes, used for search and list previews. Same rules as the phone.

use crate::block::Block;
use crate::note::{Note, NoteSummary};
use crate::search;

/// How many characters of a note's text the list preview shows.
pub const PREVIEW_LENGTH: usize = 160;

impl Block {
    /// Plain text of the block, used for note search and list previews.
    pub fn searchable_text(&self) -> String {
        match self {
            Block::Text(b) => b.text.clone(),
            Block::List(b) => lines(b.items.iter().map(|item| item.text.as_str())),
            Block::Checklist(b) => lines(
                std::iter::once(b.title.as_str())
                    .chain(b.items.iter().map(|item| item.text.as_str())),
            ),
            Block::Sheet(b) => b
                .cells
                .iter()
                .map(|row| row.join(" "))
                .collect::<Vec<_>>()
                .join("\n"),
            Block::Link(b) => format!("{} {}", b.title, b.url),
            Block::Prompt(b) => b.text.clone(),
            Block::Quote(b) => b.text.clone(),
            Block::Code(b) => b.text.clone(),
            Block::Image(_) | Block::Audio(_) | Block::Divider(_) => String::new(),
        }
    }

    /// True when the block holds no user content (used to avoid saving empty notes).
    pub fn is_blank(&self) -> bool {
        match self {
            Block::Text(b) => b.text.trim().is_empty(),
            Block::List(b) => b.items.iter().all(|item| item.text.trim().is_empty()),
            Block::Checklist(b) => {
                b.title.trim().is_empty() && b.items.iter().all(|item| item.text.trim().is_empty())
            }
            Block::Sheet(b) => b
                .cells
                .iter()
                .all(|row| row.iter().all(|cell| cell.trim().is_empty())),
            Block::Link(b) => b.title.trim().is_empty() && b.url.trim().is_empty(),
            Block::Prompt(b) => b.text.trim().is_empty(),
            Block::Quote(b) => b.text.trim().is_empty(),
            Block::Code(b) => b.text.trim().is_empty(),
            Block::Image(_) | Block::Audio(_) | Block::Divider(_) => false,
        }
    }
}

fn lines<'a>(parts: impl Iterator<Item = &'a str>) -> String {
    parts.collect::<Vec<_>>().join("\n")
}

impl Note {
    /// Text of all blocks for search and previews. A locked note keeps its content out of both.
    pub fn search_text(&self) -> String {
        if self.locked {
            return String::new();
        }
        self.blocks
            .iter()
            .map(Block::searchable_text)
            .filter(|text| !text.trim().is_empty())
            .collect::<Vec<_>>()
            .join("\n")
    }
}

/// The list preview of a note's search text.
pub fn preview(search_text: &str) -> String {
    search::flatten(search_text)
        .chars()
        .take(PREVIEW_LENGTH)
        .collect()
}

impl NoteSummary {
    pub fn from_note(note: &Note) -> Self {
        NoteSummary {
            id: note.id.clone(),
            title: note.title.clone(),
            preview: preview(&note.search_text()),
            pinned: note.pinned,
            created_at: note.created_at,
            updated_at: note.updated_at,
            folder_id: note.folder_id.clone(),
            tags: note.tags.clone(),
            color: note.color,
            trashed_at: note.trashed_at,
            locked: note.locked,
            archived: note.archived,
        }
    }
}
