//! Version history of a note.

use rusqlite::{Connection, OptionalExtension, params};
use stackpad_core::backup::{decode_blocks, encode_blocks};
use stackpad_core::block::Block;
use stackpad_core::history::{MAX_VERSIONS, ids_to_trim, should_capture};
use stackpad_core::{Note, NoteVersion};

use crate::error::Result;
use crate::rows::read_note;
use crate::store::Store;

/// Keeps `previous` as a version when the policy says so (or always with `force`, unless it equals
/// the newest version). Called just before the note is overwritten with `new_title`/`new_blocks`.
pub(crate) fn capture(
    conn: &Connection,
    previous: &Note,
    new_title: &str,
    new_blocks: &[Block],
    force: bool,
    now: i64,
) -> Result<()> {
    let blank = previous.title.trim().is_empty() && previous.blocks.iter().all(Block::is_blank);
    let changed = previous.title != new_title || previous.blocks != new_blocks;
    let latest: Option<(i64, String, String)> = conn
        .query_row(
            "SELECT captured_at, title, blocks_json FROM note_versions WHERE note_id = ?1 \
             ORDER BY id DESC LIMIT 1",
            [&previous.id],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .optional()?;
    let take = if force {
        !blank
            && latest.as_ref().is_none_or(|(_, title, blocks_json)| {
                *title != previous.title || decode_blocks(blocks_json) != previous.blocks
            })
    } else {
        should_capture(latest.as_ref().map(|(at, _, _)| *at), now, changed, blank)
    };
    if !take {
        return Ok(());
    }
    conn.execute(
        "INSERT INTO note_versions (note_id, saved_at, captured_at, title, blocks_json) \
         VALUES (?1, ?2, ?3, ?4, ?5)",
        params![
            previous.id,
            previous.updated_at,
            now,
            previous.title,
            encode_blocks(&previous.blocks)
        ],
    )?;
    let mut statement =
        conn.prepare("SELECT id FROM note_versions WHERE note_id = ?1 ORDER BY id DESC")?;
    let ids = statement
        .query_map([&previous.id], |row| row.get::<_, i64>(0))?
        .collect::<rusqlite::Result<Vec<_>>>()?;
    for id in ids_to_trim(&ids, MAX_VERSIONS) {
        conn.execute("DELETE FROM note_versions WHERE id = ?1", [id])?;
    }
    Ok(())
}

impl Store {
    /// Earlier versions of the note, newest first.
    pub fn versions(&self, note_id: &str) -> Result<Vec<NoteVersion>> {
        let mut statement = self.conn.prepare(
            "SELECT id, saved_at, title, blocks_json FROM note_versions WHERE note_id = ?1 ORDER BY id DESC",
        )?;
        let rows = statement.query_map([note_id], |row| {
            let blocks_json: String = row.get(3)?;
            Ok(NoteVersion {
                id: row.get(0)?,
                saved_at: row.get(1)?,
                title: row.get(2)?,
                blocks: decode_blocks(&blocks_json),
            })
        })?;
        Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
    }

    /// Keeps the note's current state as a version now (unless it is blank or equals the newest one).
    pub fn keep_version_now(&mut self, note_id: &str, now: i64) -> Result<()> {
        if let Some(note) = read_note(&self.conn, note_id)? {
            capture(&self.conn, &note, "", &[], true, now)?;
        }
        Ok(())
    }
}
