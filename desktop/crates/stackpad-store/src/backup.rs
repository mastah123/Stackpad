//! Making a backup file from the database and merging one back in.

use std::collections::BTreeSet;

use rusqlite::{OptionalExtension, params};
use stackpad_core::backup::{FORMAT_VERSION, MergeDecision, RestoreSummary, decide};
use stackpad_core::folder_name;
use stackpad_core::sync_model::EntryKind;
use stackpad_core::{BackupFile, Folder};

use crate::error::Result;
use crate::rows::{read_notes, write_note};
use crate::store::Store;
use crate::tombstones::clear_tombstone;

/// What a merge did, and which media files the merged notes need.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct MergeResult {
    pub summary: RestoreSummary,
    /// Media file names used by the added and replaced notes, without repeats. The caller copies
    /// these files next to the database (after checking each name with `is_safe_media_name`).
    pub media: Vec<String>,
}

impl Store {
    /// Every folder and note, including trashed and archived ones.
    pub fn snapshot(&self, app_version: &str, now: i64) -> Result<BackupFile> {
        Ok(BackupFile {
            format_version: FORMAT_VERSION,
            app_version: app_version.to_string(),
            created_at: now,
            folders: self.folders()?,
            notes: read_notes(&self.conn, "1 = 1")?,
        })
    }

    /// Merges a backup in without overwriting newer local edits: new notes are added, a note
    /// replaces the local one only when it is strictly newer, otherwise it is skipped.
    pub fn merge_backup(&mut self, backup: &BackupFile) -> Result<MergeResult> {
        let tx = self.conn.transaction()?;
        let mut known: BTreeSet<String> = {
            let mut statement = tx.prepare("SELECT id FROM folders")?;
            let ids = statement.query_map([], |row| row.get::<_, String>(0))?;
            ids.collect::<rusqlite::Result<BTreeSet<_>>>()?
        };
        for Folder {
            id,
            name,
            created_at,
            updated_at,
        } in &backup.folders
        {
            if let Some(name) = folder_name::normalize(name) {
                if known.insert(id.clone()) {
                    tx.execute(
                        "INSERT INTO folders (id, name, created_at, updated_at) VALUES (?1, ?2, ?3, ?4)",
                        params![id, name, created_at, updated_at.max(created_at)],
                    )?;
                }
            }
        }

        let mut summary = RestoreSummary::default();
        let mut media: Vec<String> = Vec::new();
        for incoming in &backup.notes {
            let existing: Option<i64> = tx
                .query_row(
                    "SELECT updated_at FROM notes WHERE id = ?1",
                    [&incoming.id],
                    |row| row.get(0),
                )
                .optional()?;
            let decision = decide(existing, incoming.updated_at);
            if decision == MergeDecision::Skip {
                summary.skipped += 1;
                continue;
            }
            let mut note = incoming.clone();
            if note
                .folder_id
                .as_ref()
                .is_some_and(|folder| !known.contains(folder))
            {
                note.folder_id = None;
            }
            for name in note.media_file_names() {
                if !media.contains(&name) {
                    media.push(name);
                }
            }
            write_note(&tx, &note, incoming.updated_at)?;
            clear_tombstone(&tx, EntryKind::Note, &note.id)?;
            match decision {
                MergeDecision::Add => summary.added += 1,
                _ => summary.updated += 1,
            }
        }
        tx.commit()?;
        Ok(MergeResult { summary, media })
    }
}
