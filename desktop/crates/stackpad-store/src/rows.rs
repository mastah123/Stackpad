//! Reading and writing note rows.

use rusqlite::{Connection, OptionalExtension, Row, params};
use stackpad_core::backup::{decode_blocks, encode_blocks};
use stackpad_core::searchable::preview;
use stackpad_core::tags;
use stackpad_core::{Note, NoteSummary};

use crate::error::Result;

pub(crate) const NOTE_COLUMNS: &str = "id, title, blocks_json, search_text, pinned, created_at, \
    updated_at, folder_id, tags, color, trashed_at, locked, archived";

pub(crate) const SUMMARY_COLUMNS: &str = "id, title, search_text, pinned, created_at, updated_at, \
    folder_id, tags, color, trashed_at, locked, archived";

fn note_from_row(row: &Row<'_>) -> rusqlite::Result<Note> {
    let blocks_json: String = row.get(2)?;
    let stored_tags: String = row.get(8)?;
    Ok(Note {
        id: row.get(0)?,
        title: row.get(1)?,
        blocks: decode_blocks(&blocks_json),
        pinned: row.get(4)?,
        created_at: row.get(5)?,
        updated_at: row.get(6)?,
        folder_id: row.get(7)?,
        tags: tags::parse(&stored_tags),
        color: row.get(9)?,
        trashed_at: row.get(10)?,
        locked: row.get(11)?,
        archived: row.get(12)?,
    })
}

fn summary_from_row(row: &Row<'_>) -> rusqlite::Result<NoteSummary> {
    let search_text: String = row.get(2)?;
    let stored_tags: String = row.get(7)?;
    Ok(NoteSummary {
        id: row.get(0)?,
        title: row.get(1)?,
        preview: preview(&search_text),
        pinned: row.get(3)?,
        created_at: row.get(4)?,
        updated_at: row.get(5)?,
        folder_id: row.get(6)?,
        tags: tags::parse(&stored_tags),
        color: row.get(8)?,
        trashed_at: row.get(9)?,
        locked: row.get(10)?,
        archived: row.get(11)?,
    })
}

pub(crate) fn read_note(conn: &Connection, id: &str) -> Result<Option<Note>> {
    let sql = format!("SELECT {NOTE_COLUMNS} FROM notes WHERE id = ?1");
    Ok(conn.query_row(&sql, [id], note_from_row).optional()?)
}

pub(crate) fn read_notes(conn: &Connection, filter: &str) -> Result<Vec<Note>> {
    let sql = format!("SELECT {NOTE_COLUMNS} FROM notes WHERE {filter} ORDER BY created_at, id");
    let mut statement = conn.prepare(&sql)?;
    let rows = statement.query_map([], note_from_row)?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

/// Summaries of the notes matching the SQL `filter`, in the SQL order `order`.
pub(crate) fn read_summaries(
    conn: &Connection,
    filter: &str,
    order: &str,
) -> Result<Vec<NoteSummary>> {
    let sql = format!("SELECT {SUMMARY_COLUMNS} FROM notes WHERE {filter} ORDER BY {order}");
    let mut statement = conn.prepare(&sql)?;
    let rows = statement.query_map([], summary_from_row)?;
    Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
}

/// Writes the note, replacing any note with the same id. `updated_at` is stored as given.
pub(crate) fn write_note(conn: &Connection, note: &Note, updated_at: i64) -> Result<()> {
    conn.execute(
        "INSERT OR REPLACE INTO notes (id, title, blocks_json, search_text, pinned, created_at, \
         updated_at, folder_id, tags, color, trashed_at, locked, archived) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)",
        params![
            note.id,
            note.title,
            encode_blocks(&note.blocks),
            note.search_text(),
            note.pinned,
            note.created_at,
            updated_at,
            note.folder_id,
            tags::serialize(&note.tags),
            note.color,
            note.trashed_at,
            note.locked,
            note.archived,
        ],
    )?;
    Ok(())
}
