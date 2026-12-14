//! Stackpad core: the note model and the file formats, shared by the desktop app and the sync code.
//!
//! The JSON written here must stay readable by the Android app and the other way round, so the field
//! names and enum spellings follow the phone's `kotlinx.serialization` output exactly. The golden
//! files in `tests/fixtures` are the contract.

pub mod backup;
pub mod block;
pub mod duplicate;
pub mod export;
pub mod folder_name;
pub mod history;
pub mod note;
pub mod search;
pub mod searchable;
pub mod sync_model;
pub mod tags;
pub mod trash;
pub mod utf16;

pub use backup::{BackupError, BackupFile, BackupFolder, BackupNote};
pub use block::Block;
pub use note::{Folder, Note, NoteSummary, NoteVersion};
