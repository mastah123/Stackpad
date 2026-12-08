//! The database layout and its version.

use rusqlite::Connection;

use crate::error::{Error, Result};

/// The layout version this code writes (stored in SQLite's `user_version`).
pub const CURRENT_VERSION: i32 = 2;

const CREATE_V1: &str = "
CREATE TABLE IF NOT EXISTS notes (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL,
    blocks_json TEXT NOT NULL,
    search_text TEXT NOT NULL,
    pinned INTEGER NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    folder_id TEXT,
    tags TEXT NOT NULL DEFAULT '',
    color INTEGER NOT NULL DEFAULT 0,
    trashed_at INTEGER,
    locked INTEGER NOT NULL DEFAULT 0,
    archived INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS index_notes_updated_at ON notes (updated_at);
CREATE INDEX IF NOT EXISTS index_notes_folder_id ON notes (folder_id);
CREATE TABLE IF NOT EXISTS folders (
    id TEXT PRIMARY KEY NOT NULL,
    name TEXT NOT NULL,
    created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS note_versions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    note_id TEXT NOT NULL,
    saved_at INTEGER NOT NULL,
    captured_at INTEGER NOT NULL,
    title TEXT NOT NULL,
    blocks_json TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS index_note_versions_note_id ON note_versions (note_id);
";

/// Version 2: folders remember when they changed, and deletions are remembered for sync.
const MIGRATE_V2: &str = "
ALTER TABLE folders ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0;
UPDATE folders SET updated_at = created_at;
CREATE TABLE IF NOT EXISTS tombstones (
    kind TEXT NOT NULL,
    id TEXT NOT NULL,
    deleted_at INTEGER NOT NULL,
    PRIMARY KEY (kind, id)
);
";

/// Creates or upgrades the tables and refuses one made by a newer app.
pub fn prepare(conn: &Connection) -> Result<()> {
    let found: i32 = conn.pragma_query_value(None, "user_version", |row| row.get(0))?;
    if found > CURRENT_VERSION {
        return Err(Error::NewerDatabase {
            found,
            supported: CURRENT_VERSION,
        });
    }
    conn.execute_batch(CREATE_V1)?;
    if found < 2 {
        conn.execute_batch(MIGRATE_V2)?;
    }
    conn.execute_batch(&format!("PRAGMA user_version = {CURRENT_VERSION};"))?;
    Ok(())
}
