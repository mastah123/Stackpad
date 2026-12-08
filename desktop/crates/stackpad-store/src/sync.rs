//! What the sync needs from the database: a list of everything, and applying what the peer sent.

use rusqlite::params;
use stackpad_core::sync_model::{Entry, EntryKind, tombstone_cutoff};
use stackpad_core::{Folder, Note};

use crate::error::Result;
use crate::rows::{read_note, write_note};
use crate::store::Store;
use crate::tombstones::{clear_tombstone, record_tombstone};
use crate::versions::capture;

/// An owned [`Entry`].
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SyncEntry {
    pub kind: EntryKind,
    pub id: String,
    pub updated_at: i64,
    pub deleted: bool,
}

impl SyncEntry {
    pub fn as_entry(&self) -> Entry<'_> {
        Entry {
            kind: self.kind,
            id: &self.id,
            updated_at: self.updated_at,
            deleted: self.deleted,
        }
    }
}

impl Store {
    /// Every note (also trashed and archived), folder and remembered deletion, without content.
    pub fn sync_entries(&self) -> Result<Vec<SyncEntry>> {
        let mut entries = Vec::new();
        for (kind, sql, deleted) in [
            (EntryKind::Note, "SELECT id, updated_at FROM notes", false),
            (
                EntryKind::Folder,
                "SELECT id, updated_at FROM folders",
                false,
            ),
            (
                EntryKind::Note,
                "SELECT id, deleted_at FROM tombstones WHERE kind = 'note'",
                true,
            ),
            (
                EntryKind::Folder,
                "SELECT id, deleted_at FROM tombstones WHERE kind = 'folder'",
                true,
            ),
        ] {
            let mut statement = self.conn.prepare(sql)?;
            let rows = statement.query_map([], |row| Ok((row.get(0)?, row.get(1)?)))?;
            for row in rows {
                let (id, updated_at) = row?;
                entries.push(SyncEntry {
                    kind,
                    id,
                    updated_at,
                    deleted,
                });
            }
        }
        Ok(entries)
    }

    /// The notes with these ids that exist (a missing id is skipped).
    pub fn notes_by_ids(&self, ids: &[String]) -> Result<Vec<Note>> {
        let mut notes = Vec::new();
        for id in ids {
            notes.extend(read_note(&self.conn, id)?);
        }
        Ok(notes)
    }

    pub fn folders_by_ids(&self, ids: &[String]) -> Result<Vec<Folder>> {
        Ok(self
            .folders()?
            .into_iter()
            .filter(|folder| ids.contains(&folder.id))
            .collect())
    }

    /// Stores a note received from the peer exactly as sent (its `updated_at` is kept). With
    /// `keep_local_version`, the note it replaces is first kept in the history. A folder this
    /// device does not have is dropped from the note.
    pub fn apply_pulled_note(
        &mut self,
        incoming: &Note,
        keep_local_version: bool,
        now: i64,
    ) -> Result<()> {
        let tx = self.conn.transaction()?;
        if keep_local_version {
            if let Some(previous) = read_note(&tx, &incoming.id)? {
                capture(&tx, &previous, &incoming.title, &incoming.blocks, true, now)?;
            }
        }
        let mut note = incoming.clone();
        if let Some(folder) = &note.folder_id {
            let exists: bool = tx.query_row(
                "SELECT EXISTS (SELECT 1 FROM folders WHERE id = ?1)",
                [folder],
                |row| row.get(0),
            )?;
            if !exists {
                note.folder_id = None;
            }
        }
        write_note(&tx, &note, incoming.updated_at)?;
        clear_tombstone(&tx, EntryKind::Note, &note.id)?;
        tx.commit()?;
        Ok(())
    }

    /// Stores a folder received from the peer, keeping its times.
    pub fn apply_pulled_folder(&mut self, incoming: &Folder) -> Result<()> {
        let tx = self.conn.transaction()?;
        tx.execute(
            "INSERT OR REPLACE INTO folders (id, name, created_at, updated_at) \
             VALUES (?1, ?2, ?3, ?4)",
            params![
                incoming.id,
                incoming.name,
                incoming.created_at,
                incoming.updated_at.max(incoming.created_at)
            ],
        )?;
        clear_tombstone(&tx, EntryKind::Folder, &incoming.id)?;
        tx.commit()?;
        Ok(())
    }

    /// Deletes something because the peer deleted it at `deleted_at`, and remembers that time.
    /// Notes in a deleted folder lose the folder without counting as edited (the peer did the same).
    pub fn apply_deletion(&mut self, kind: EntryKind, id: &str, deleted_at: i64) -> Result<()> {
        let tx = self.conn.transaction()?;
        match kind {
            EntryKind::Note => {
                tx.execute("DELETE FROM note_versions WHERE note_id = ?1", [id])?;
                tx.execute("DELETE FROM notes WHERE id = ?1", [id])?;
            }
            EntryKind::Folder => {
                tx.execute(
                    "UPDATE notes SET folder_id = NULL WHERE folder_id = ?1",
                    [id],
                )?;
                tx.execute("DELETE FROM folders WHERE id = ?1", [id])?;
            }
        }
        record_tombstone(&tx, kind, id, deleted_at)?;
        tx.commit()?;
        Ok(())
    }

    /// Forgets deletions older than the retention period. Returns how many.
    pub fn purge_tombstones(&mut self, now: i64) -> Result<usize> {
        Ok(self.conn.execute(
            "DELETE FROM tombstones WHERE deleted_at <= ?1",
            [tombstone_cutoff(now)],
        )?)
    }
}
