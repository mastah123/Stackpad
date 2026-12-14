//! The note being edited and when it is saved. No window code, so it is tested with a real
//! (in-memory) database.

use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{Duration, Instant};

use stackpad_core::{Block, Note};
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

/// Edits closer together than this share one undo step (typing is one step per second).
const UNDO_GAP: Duration = Duration::from_millis(1000);
const UNDO_LIMIT: usize = 100;

/// What undo and redo bring back: the title and the blocks.
#[derive(Clone, PartialEq)]
struct Snapshot {
    title: String,
    blocks: Vec<Block>,
}

impl Snapshot {
    fn of(note: &Note) -> Snapshot {
        Snapshot {
            title: note.title.clone(),
            blocks: note.blocks.clone(),
        }
    }
}

pub struct Workspace {
    store: Arc<Mutex<Store>>,
    current: Option<Note>,
    /// The `updated_at` the open note had in the database when it was loaded or last saved
    /// (0 for a note that was never saved).
    base: i64,
    dirty: bool,
    undo: Vec<Snapshot>,
    redo: Vec<Snapshot>,
    last_step: Option<Instant>,
}

impl Workspace {
    pub fn new(store: Arc<Mutex<Store>>) -> Self {
        Workspace {
            store,
            current: None,
            base: 0,
            dirty: false,
            undo: Vec::new(),
            redo: Vec::new(),
            last_step: None,
        }
    }

    fn forget_history(&mut self) {
        self.undo.clear();
        self.redo.clear();
        self.last_step = None;
    }

    pub fn can_undo(&self) -> bool {
        self.editable() && !self.undo.is_empty()
    }

    pub fn can_redo(&self) -> bool {
        self.editable() && !self.redo.is_empty()
    }

    /// Goes back one step. False when there is nothing to undo.
    pub fn undo(&mut self) -> bool {
        self.travel(true)
    }

    /// Goes forward again after an undo.
    pub fn redo(&mut self) -> bool {
        self.travel(false)
    }

    fn travel(&mut self, backwards: bool) -> bool {
        if !self.editable() {
            return false;
        }
        let Some(note) = self.current.as_mut() else {
            return false;
        };
        let (from, to) = if backwards {
            (&mut self.undo, &mut self.redo)
        } else {
            (&mut self.redo, &mut self.undo)
        };
        let Some(target) = from.pop() else {
            return false;
        };
        to.push(Snapshot::of(note));
        note.title = target.title;
        note.blocks = target.blocks;
        self.dirty = true;
        self.last_step = None;
        true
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
        self.forget_history();
        flushed
    }

    /// Saves pending edits, then starts a new empty note. It is saved with the first edit.
    pub fn start_new(&mut self, id: String, block_id: String, now: i64) -> Flush {
        let flushed = self.flush(now);
        self.current = Some(editor::new_note(id, block_id, now));
        self.base = 0;
        self.dirty = false;
        self.forget_history();
        flushed
    }

    pub fn close(&mut self, now: i64) -> Flush {
        let flushed = self.flush(now);
        self.current = None;
        self.base = 0;
        self.dirty = false;
        self.forget_history();
        flushed
    }

    /// Changes the open note (ignored when it is not editable) and marks it for saving.
    pub fn edit(&mut self, change: impl FnOnce(&mut Note)) {
        self.edit_step(false, change);
    }

    /// Like [`Workspace::edit`]. With `own_step` the change is always its own undo step (adding,
    /// moving or deleting a block); otherwise edits within one second share a step.
    pub fn edit_step(&mut self, own_step: bool, change: impl FnOnce(&mut Note)) {
        if !self.editable() {
            return;
        }
        if let Some(note) = self.current.as_mut() {
            let due = own_step || self.last_step.is_none_or(|at| at.elapsed() >= UNDO_GAP);
            if due {
                self.undo.push(Snapshot::of(note));
                if self.undo.len() > UNDO_LIMIT {
                    self.undo.remove(0);
                }
                self.redo.clear();
            }
            self.last_step = Some(Instant::now());
            change(note);
            self.dirty = true;
        }
    }

    /// Replaces the title and blocks (restoring an earlier version) as one undo step.
    pub fn replace_content(&mut self, title: String, blocks: Vec<Block>) {
        self.edit_step(true, |note| {
            note.title = title;
            note.blocks = blocks;
        });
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
                    // Fields one by one: `store` still borrows `self.store`.
                    self.undo.clear();
                    self.redo.clear();
                    self.last_step = None;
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
                self.forget_history();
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
    fn undo_and_redo_walk_through_steps() {
        let (_store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        ws.edit_step(true, |note| editor::set_text(note, 0, 0, "one"));
        ws.edit_step(true, |note| editor::set_text(note, 0, 0, "two"));
        assert!(ws.can_undo() && !ws.can_redo());
        assert!(ws.undo());
        assert_eq!(editor::rows(ws.note().unwrap())[0].text, "one");
        assert!(ws.can_redo());
        assert!(ws.redo());
        assert_eq!(editor::rows(ws.note().unwrap())[0].text, "two");
        assert!(ws.undo() && ws.undo());
        assert_eq!(editor::rows(ws.note().unwrap())[0].text, "");
        assert!(!ws.undo());
    }

    #[test]
    fn typing_close_together_is_one_step_and_a_new_edit_clears_redo() {
        let (_store, mut ws) = setup();
        ws.start_new("n".into(), "b".into(), 1);
        type_text(&mut ws, "a");
        type_text(&mut ws, "ab");
        type_text(&mut ws, "abc");
        assert!(ws.undo());
        assert_eq!(editor::rows(ws.note().unwrap())[0].text, "");
        assert!(!ws.can_undo());
        assert!(ws.can_redo());
        type_text(&mut ws, "x");
        assert!(!ws.can_redo());
    }

    #[test]
    fn opening_another_note_forgets_the_steps() {
        let (_store, mut ws) = setup();
        ws.start_new("a".into(), "b".into(), 1);
        type_text(&mut ws, "text");
        ws.start_new("c".into(), "d".into(), 2);
        assert!(!ws.can_undo());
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
