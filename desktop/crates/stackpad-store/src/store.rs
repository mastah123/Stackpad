use std::path::Path;

use rusqlite::Connection;

use crate::error::Result;
use crate::schema;

/// The local database. Methods are spread over the other modules of this crate by topic
/// (notes, folders, versions, backup).
pub struct Store {
    pub(crate) conn: Connection,
}

impl Store {
    /// Opens (and creates, when new) the database file at `path`.
    pub fn open(path: &Path) -> Result<Self> {
        let conn = Connection::open(path)?;
        // Write-ahead logging keeps reads working while a note is saved.
        conn.execute_batch("PRAGMA journal_mode = WAL;")?;
        schema::prepare(&conn)?;
        Ok(Store { conn })
    }

    /// A throwaway database in memory, for tests.
    pub fn open_in_memory() -> Result<Self> {
        let conn = Connection::open_in_memory()?;
        schema::prepare(&conn)?;
        Ok(Store { conn })
    }
}
