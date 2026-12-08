//! Folders.

use rusqlite::params;
use stackpad_core::Folder;
use stackpad_core::folder_name;

use crate::error::Result;
use crate::store::Store;

impl Store {
    /// Folders in alphabetical order.
    pub fn folders(&self) -> Result<Vec<Folder>> {
        let mut statement = self
            .conn
            .prepare("SELECT id, name, created_at FROM folders ORDER BY name COLLATE NOCASE, id")?;
        let rows = statement.query_map([], |row| {
            Ok(Folder {
                id: row.get(0)?,
                name: row.get(1)?,
                created_at: row.get(2)?,
            })
        })?;
        Ok(rows.collect::<rusqlite::Result<Vec<_>>>()?)
    }

    /// Creates a folder named `raw` (cleaned up). `None` when no usable name is left.
    pub fn create_folder(&mut self, id: &str, raw: &str, now: i64) -> Result<Option<Folder>> {
        let Some(name) = folder_name::normalize(raw) else {
            return Ok(None);
        };
        self.conn.execute(
            "INSERT OR REPLACE INTO folders (id, name, created_at) VALUES (?1, ?2, ?3)",
            params![id, name, now],
        )?;
        Ok(Some(Folder {
            id: id.to_string(),
            name,
            created_at: now,
        }))
    }

    /// Renames a folder. False when the name is unusable or the folder does not exist.
    pub fn rename_folder(&mut self, id: &str, raw: &str) -> Result<bool> {
        let Some(name) = folder_name::normalize(raw) else {
            return Ok(false);
        };
        let changed = self.conn.execute(
            "UPDATE folders SET name = ?1 WHERE id = ?2",
            params![name, id],
        )?;
        Ok(changed > 0)
    }

    /// Deletes a folder. Its notes stay, without a folder.
    pub fn delete_folder(&mut self, id: &str) -> Result<()> {
        let tx = self.conn.transaction()?;
        tx.execute(
            "UPDATE notes SET folder_id = NULL WHERE folder_id = ?1",
            [id],
        )?;
        tx.execute("DELETE FROM folders WHERE id = ?1", [id])?;
        tx.commit()?;
        Ok(())
    }
}
