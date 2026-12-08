//! Stackpad local storage: notes, folders and version history in one SQLite file.
//!
//! The tables mirror the phone's database (snake_case columns), so the same rules apply: a note's
//! blocks are stored as the phone's JSON, search text is kept next to them, and version history
//! follows the same spacing and limit.

mod backup;
mod error;
mod folders;
mod notes;
mod rows;
mod schema;
mod store;
mod sync;
mod tombstones;
mod versions;

pub use backup::MergeResult;
pub use error::{Error, Result};
pub use store::Store;
pub use sync::SyncEntry;
