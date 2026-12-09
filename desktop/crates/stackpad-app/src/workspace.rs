//! The note being edited and when it is saved. No window code, so it is tested with a real
//! (in-memory) database.

use std::sync::{Arc, Mutex, MutexGuard};

use stackpad_core::Note;
use stackpad_store::Store;

use crate::editor;

pub fn locked<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
}

/// What a save did.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Flush {
    /// Nothing was waiting to be saved.
    Nothing,
    Saved,
    /// The note was changed or deleted by a sync meanwhile; the last edits were not saved and
    /// the note was reloaded.
    Conflict,
    /// The database refused; the edits are kept and saving is tried again.
    Failed,
}

pub struct Workspace {
    store: Arc<Mutex<Store>>,
    current: Option<Note>,
    /// The `updated_at` the open note had in the database when it was loaded or last saved
    /// (0 for a note that was never saved).
    base: i64,
    dirty: bool,
}

impl Workspace {
    pub fn new(store: Arc<Mutex<Store>>) -> Self {
        Workspace {
            store,
            current: None,
            base: 0,
            dirty: false,
        }
    }

    pub fn note(&self) -> Option<&Note> {
        self.current.as_ref()
    }

    pub fn is_dirty(&self) -> bool {
        self.dirty
    }

    /// Locked and trashed notes are only shown.
    pub fn editable(&self) -> bool {
        self.current
            .as_ref()
            .is_some_and(|note| !note.locked && !note.is_trashed())
    }

    /// Saves pending edits, then opens the note with this id (or closes the editor when it does
    /// not exist). Returns the result of the save.
    pub fn open(&mut self, id: &str, now: i64) -> Flush {
        let flushed = self.flush(now);
        self.current = locked(&self.store).note(id).ok().flatten();
        self.base = self.current.as_ref().map_or(0, |note| note.updated_at);
        self.dirty = false;
        flushed
    }

    /// Saves pending edits, then starts a new empty note. It is saved with the first edit.
    pub fn start_new(&mut self, id: String, block_id: String, now: i64) -> Flush {
        let flushed = self.flush(now);
        self.current = Some(editor::new_note(id, block_id, now));
        self.base = 0;
        self.dirty = false;
        flushed
    }

    pub fn close(&mut self, now: i64) -> Flush {
        let flushed = self.flush(now);
        self.current = None;
        self.base = 0;
        self.dirty = false;
        flushed
    }

    /// Changes the open note (ignored when it is not editable) and marks it for saving.
    pub fn edit(&mut self, change: impl FnOnce(&mut Note)) {
        if !self.editable() {
            return;
        }
        if let Some(note) = self.current.as_mut() {
            change(note);
            self.dirty = true;
        }
    }

    pub fn flush(&mut self, now: i64) -> Flush {
        if !self.dirty {
            return Flush::Nothing;
        }
        let Some(note) = self.current.clone() else {
            self.dirty = false;
            return Flush::Nothing;
        };
        let mut store = locked(&self.store);
        if self.base != 0 {
            match store.note(&note.id) {
                Ok(Some(stored)) if stored.updated_at == self.base => {}
                Ok(stored) => {
                    self.base = stored.as_ref().map_or(0, |s| s.updated_at);
                    self.current = stored;
                    self.dirty = false;
                    return Flush::Conflict;
                }
                Err(_) => return Flush::Failed,
            }
        }
        if store.save_note(&note, now).is_err() {
            return Flush::Failed;
        }
        self.base = now;
        self.dirty = false;
        Flush::Saved
    }

    /// Reloads the open note from the database (after a sync or an organizing change), unless it
    /// has edits waiting to be saved.
    pub fn reload(&mut self) {
        if self.dirty {
            return;
        }
        if let Some(id) = self.current.as_ref().map(|n| n.id.clone()) {
            let stored = locked(&self.store).note(&id).ok().flatten();
            // A note that was never saved stays as it is.
            if stored.is_some() || self.base != 0 {
                self.base = stored.as_ref().map_or(0, |n| n.updated_at);
                self.current = stored;
            }
        }
    }

    /// Saves pending edits, runs `change` on the database for the open note, and reloads it.
    /// False when there is no saved open note or the change failed.
    pub fn organize(
        &mut self,
        now: i64,
        change: impl FnOnce(&mut Store, &str, i64) -> Result<(), stackpad_store::Error>,
    ) -> bool {
        self.flush(now);
        let Some(id) = self.current.as_ref().map(|n| n.id.clone()) else {
            return false;
        };
        if self.base == 0 {
            return false;
        }
        let ok = change(&mut locked(&self.store), &id, now).is_ok();
        self.reload();
        ok
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn setup() -> (Arc<Mutex<Store>>, Workspace) {
        let store = Arc::new(Mutex::new(Store::open_in_memory().unwrap()));
        (store.clone(), Workspace::new(store))
    }

    fn type_text(ws: &mut Workspace, text: &str) {
        ws.edit(|note| editor::set_text(note, 0, 0, text));
    }

    #[test]
    fn a_new_note_is_saved_with_the_first_edit_only() {
        let (store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 10);
        assert_eq!(ws.flush(11), Flush::Nothing);
        assert!(locked(&store).note("n").unwrap().is_none());
        type_text(&mut ws, "hello");
        assert_eq!(ws.flush(12), Flush::Saved);
        let saved = locked(&store).note("n").unwrap().unwrap();
        assert_eq!(saved.updated_at, 12);
        assert_eq!(editor::rows(&saved)[0].text, "hello");
        assert_eq!(ws.flush(13), Flush::Nothing);
    }

    #[test]
    fn switching_notes_saves_the_pending_edit() {
        let (store, mut ws) = setup();
        ws.start_new("a".into(), "b".into(), 1);
        type_text(&mut ws, "first");
        ws.start_new("b".into(), "b2".into(), 5);
        assert_eq!(
            editor::rows(&locked(&store).note("a").unwrap().unwrap())[0].text,
            "first"
        );
    }

    #[test]
    fn a_sync_that_changed_the_note_wins_over_late_edits() {
        let (store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        type_text(&mut ws, "mine");
        ws.flush(2);
        type_text(&mut ws, "mine, edited");
        // A sync replaces the note meanwhile.
        let mut theirs = locked(&store).note("n").unwrap().unwrap();
        editor::set_text(&mut theirs, 0, 0, "from phone");
        theirs.updated_at = 40;
        locked(&store)
            .apply_pulled_note(&theirs, false, 50)
            .unwrap();
        assert_eq!(ws.flush(60), Flush::Conflict);
        assert_eq!(editor::rows(ws.note().unwrap())[0].text, "from phone");
        assert!(!ws.is_dirty());
    }

    #[test]
    fn a_note_deleted_by_a_sync_closes_the_editor() {
        let (store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        type_text(&mut ws, "x");
        ws.flush(2);
        type_text(&mut ws, "y");
        locked(&store).delete_forever("n", 3).unwrap();
        assert_eq!(ws.flush(4), Flush::Conflict);
        assert!(ws.note().is_none());
    }

    #[test]
    fn locked_and_trashed_notes_cannot_be_edited() {
        let (store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        type_text(&mut ws, "x");
        ws.flush(2);
        locked(&store).move_to_trash("n", 3).unwrap();
        ws.open("n", 4);
        assert!(!ws.editable());
        type_text(&mut ws, "changed");
        assert!(!ws.is_dirty());
    }

    #[test]
    fn organizing_keeps_the_text_and_reloads_the_flags() {
        let (store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        type_text(&mut ws, "keep me");
        // The pending edit is saved first, then the pin is set on top of it.
        assert!(ws.organize(5, |s, id, now| s.set_pinned(&[id.to_string()], true, now)));
        let note = ws.note().unwrap();
        assert!(note.pinned);
        assert_eq!(editor::rows(note)[0].text, "keep me");
        assert!(locked(&store).note("n").unwrap().unwrap().pinned);
    }

    #[test]
    fn organizing_an_unsaved_note_does_nothing() {
        let (_, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        assert!(!ws.organize(5, |s, id, now| s.set_pinned(&[id.to_string()], true, now)));
    }
}
