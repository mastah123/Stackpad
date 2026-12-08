//! Saving, listing, searching and organizing notes.

use std::collections::{BTreeSet, HashMap};

use rusqlite::params;
use stackpad_core::search;
use stackpad_core::sync_model::EntryKind;
use stackpad_core::tags::{self, TagCount};
use stackpad_core::trash;
use stackpad_core::{Note, NoteSummary};

use crate::error::Result;
use crate::rows::{read_note, read_summaries, write_note};
use crate::store::Store;
use crate::tombstones::{clear_tombstone, record_tombstone};
use crate::versions::capture;

const ACTIVE: &str = "trashed_at IS NULL AND archived = 0";

impl Store {
    /// Saves the note with `updated_at = now`. The previous state may be kept as a version first.
    pub fn save_note(&mut self, draft: &Note, now: i64) -> Result<()> {
        let tx = self.conn.transaction()?;
        if let Some(previous) = read_note(&tx, &draft.id)? {
            capture(&tx, &previous, &draft.title, &draft.blocks, false, now)?;
        }
        write_note(&tx, draft, now)?;
        clear_tombstone(&tx, EntryKind::Note, &draft.id)?;
        tx.commit()?;
        Ok(())
    }

    pub fn note(&self, id: &str) -> Result<Option<Note>> {
        read_note(&self.conn, id)
    }

    /// Notes in the main list, most recently edited first. Pinning and grouping are the caller's job.
    pub fn active_notes(&self) -> Result<Vec<NoteSummary>> {
        read_summaries(&self.conn, ACTIVE, "updated_at DESC, id")
    }

    pub fn archived_notes(&self) -> Result<Vec<NoteSummary>> {
        read_summaries(
            &self.conn,
            "trashed_at IS NULL AND archived = 1",
            "updated_at DESC, id",
        )
    }

    /// Notes in the trash, most recently trashed first.
    pub fn trashed_notes(&self) -> Result<Vec<NoteSummary>> {
        read_summaries(&self.conn, "trashed_at IS NOT NULL", "trashed_at DESC, id")
    }

    /// Notes in the main list that contain every word of `query` in the title, text or tags, each
    /// with a snippet around the first match. A blank query gives the whole list.
    pub fn search(&self, query: &str) -> Result<Vec<NoteSummary>> {
        let words = search::words(query);
        let mut content_of: HashMap<String, String> = HashMap::new();
        let mut statement = self.conn.prepare(&format!(
            "SELECT id, title, search_text, tags FROM notes WHERE {ACTIVE}"
        ))?;
        let rows = statement.query_map([], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, String>(1)?,
                row.get::<_, String>(2)?,
                row.get::<_, String>(3)?,
            ))
        })?;
        for row in rows {
            let (id, title, content, stored_tags) = row?;
            if search::matches(&words, &title, &content, &tags::parse(&stored_tags)) {
                content_of.insert(id, content);
            }
        }
        let mut summaries = self.active_notes()?;
        summaries.retain(|summary| content_of.contains_key(&summary.id));
        if !words.is_empty() {
            for summary in &mut summaries {
                if let Some(content) = content_of.get(&summary.id) {
                    summary.preview = search::snippet(content, &words, search::SNIPPET_LENGTH);
                }
            }
        }
        Ok(summaries)
    }

    /// Tags of the notes in the main list with how many notes use each.
    pub fn tag_counts(&self) -> Result<Vec<TagCount>> {
        let mut statement = self.conn.prepare(&format!(
            "SELECT tags FROM notes WHERE {ACTIVE} AND tags != ''"
        ))?;
        let rows = statement.query_map([], |row| row.get::<_, String>(0))?;
        let mut per_note = Vec::new();
        for stored in rows {
            per_note.push(tags::parse(&stored?));
        }
        Ok(tags::count(&per_note))
    }

    pub fn set_pinned(&mut self, ids: &[String], pinned: bool, now: i64) -> Result<()> {
        self.for_each_id(ids, |tx, id| {
            tx.execute(
                "UPDATE notes SET pinned = ?1, updated_at = ?2 WHERE id = ?3",
                params![pinned, now, id],
            )?;
            Ok(())
        })
    }

    pub fn set_archived(&mut self, ids: &[String], archived: bool, now: i64) -> Result<()> {
        self.for_each_id(ids, |tx, id| {
            tx.execute(
                "UPDATE notes SET archived = ?1, updated_at = ?2 WHERE id = ?3",
                params![archived, now, id],
            )?;
            Ok(())
        })
    }

    pub fn set_folder(&mut self, ids: &[String], folder_id: Option<&str>, now: i64) -> Result<()> {
        self.for_each_id(ids, |tx, id| {
            tx.execute(
                "UPDATE notes SET folder_id = ?1, updated_at = ?2 WHERE id = ?3",
                params![folder_id, now, id],
            )?;
            Ok(())
        })
    }

    pub fn set_color(&mut self, id: &str, color: i32, now: i64) -> Result<()> {
        self.conn.execute(
            "UPDATE notes SET color = ?1, updated_at = ?2 WHERE id = ?3",
            params![color, now, id],
        )?;
        Ok(())
    }

    pub fn set_tags(&mut self, id: &str, new_tags: &[String], now: i64) -> Result<()> {
        self.conn.execute(
            "UPDATE notes SET tags = ?1, updated_at = ?2 WHERE id = ?3",
            params![tags::serialize(new_tags), now, id],
        )?;
        Ok(())
    }

    /// Runs `change` for every id in one transaction.
    fn for_each_id(
        &mut self,
        ids: &[String],
        change: impl Fn(&rusqlite::Transaction<'_>, &str) -> Result<()>,
    ) -> Result<()> {
        let tx = self.conn.transaction()?;
        for id in ids {
            change(&tx, id)?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn move_to_trash(&mut self, id: &str, now: i64) -> Result<()> {
        self.conn.execute(
            "UPDATE notes SET trashed_at = ?1, updated_at = ?1 WHERE id = ?2",
            params![now, id],
        )?;
        Ok(())
    }

    pub fn restore_from_trash(&mut self, id: &str, now: i64) -> Result<()> {
        self.conn.execute(
            "UPDATE notes SET trashed_at = NULL, updated_at = ?1 WHERE id = ?2",
            params![now, id],
        )?;
        Ok(())
    }

    /// Permanently deletes the note and its history. Media files are the caller's job: see
    /// [`Store::used_media_names`].
    pub fn delete_forever(&mut self, id: &str, now: i64) -> Result<()> {
        let tx = self.conn.transaction()?;
        tx.execute("DELETE FROM note_versions WHERE note_id = ?1", [id])?;
        if tx.execute("DELETE FROM notes WHERE id = ?1", [id])? > 0 {
            record_tombstone(&tx, EntryKind::Note, id, now)?;
        }
        tx.commit()?;
        Ok(())
    }

    /// Deletes every note in the trash. Returns how many.
    pub fn empty_trash(&mut self, now: i64) -> Result<usize> {
        self.delete_where("trashed_at IS NOT NULL", &[], now)
    }

    /// Deletes notes that have been in the trash longer than the retention period. Returns how many.
    pub fn purge_expired_trash(&mut self, now: i64) -> Result<usize> {
        self.delete_where(
            "trashed_at IS NOT NULL AND trashed_at <= ?1",
            &[&trash::cutoff(now)],
            now,
        )
    }

    fn delete_where(
        &mut self,
        filter: &str,
        args: &[&dyn rusqlite::ToSql],
        now: i64,
    ) -> Result<usize> {
        let tx = self.conn.transaction()?;
        let ids: Vec<String> = {
            let mut statement = tx.prepare(&format!("SELECT id FROM notes WHERE {filter}"))?;
            let rows = statement.query_map(args, |row| row.get(0))?;
            rows.collect::<rusqlite::Result<_>>()?
        };
        for id in &ids {
            record_tombstone(&tx, EntryKind::Note, id, now)?;
        }
        tx.execute(
            &format!(
                "DELETE FROM note_versions WHERE note_id IN (SELECT id FROM notes WHERE {filter})"
            ),
            args,
        )?;
        let count = tx.execute(&format!("DELETE FROM notes WHERE {filter}"), args)?;
        tx.commit()?;
        Ok(count)
    }

    /// Every media file name used by any note or by any kept version (to find files nobody needs).
    pub fn used_media_names(&self) -> Result<BTreeSet<String>> {
        let mut names = BTreeSet::new();
        for table in ["notes", "note_versions"] {
            let mut statement = self
                .conn
                .prepare(&format!("SELECT blocks_json FROM {table}"))?;
            let rows = statement.query_map([], |row| row.get::<_, String>(0))?;
            for json in rows {
                for block in stackpad_core::backup::decode_blocks(&json?) {
                    names.extend(block.media_file_names());
                }
            }
        }
        Ok(names)
    }
}
