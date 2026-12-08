//! Remembering deletions so they can reach a device that was offline.

use rusqlite::{Connection, params};
use stackpad_core::sync_model::EntryKind;

use crate::error::Result;

pub(crate) fn record_tombstone(
    conn: &Connection,
    kind: EntryKind,
    id: &str,
    deleted_at: i64,
) -> Result<()> {
    conn.execute(
        "INSERT OR REPLACE INTO tombstones (kind, id, deleted_at) VALUES (?1, ?2, ?3)",
        params![kind.as_str(), id, deleted_at],
    )?;
    Ok(())
}

/// Called when something with this id exists again.
pub(crate) fn clear_tombstone(conn: &Connection, kind: EntryKind, id: &str) -> Result<()> {
    conn.execute(
        "DELETE FROM tombstones WHERE kind = ?1 AND id = ?2",
        params![kind.as_str(), id],
    )?;
    Ok(())
}
