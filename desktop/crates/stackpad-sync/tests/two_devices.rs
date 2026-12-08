//! Two in-memory devices synced through the plan, without a network.

use stackpad_core::Note;
use stackpad_core::block::{Block, TextBlock, TextLevel, TextSize};
use stackpad_core::sync_model::{Entry, EntryKind};
use stackpad_store::Store;
use stackpad_sync::plan::{Action, Context, Step, plan};

fn note(id: &str, title: &str) -> Note {
    Note {
        id: id.into(),
        title: title.into(),
        blocks: vec![Block::Text(TextBlock {
            id: "b".into(),
            level: TextLevel::Paragraph,
            text: title.into(),
            spans: Vec::new(),
            size: TextSize::Normal,
        })],
        pinned: false,
        created_at: 1,
        updated_at: 1,
        folder_id: None,
        tags: Vec::new(),
        color: 0,
        trashed_at: None,
        locked: false,
        archived: false,
    }
}

fn steps_for(
    me: &Store,
    other: &Store,
    last: Option<i64>,
    me_id: &str,
    other_id: &str,
) -> Vec<Step> {
    let mine = me.sync_entries().unwrap();
    let theirs = other.sync_entries().unwrap();
    let mine: Vec<Entry> = mine.iter().map(|e| e.as_entry()).collect();
    let theirs: Vec<Entry> = theirs.iter().map(|e| e.as_entry()).collect();
    plan(
        &mine,
        &theirs,
        &Context {
            last_sync_at: last,
            peer_clock_offset_ms: 0,
            local_device: me_id,
            peer_device: other_id,
        },
    )
}

/// Applies the steps that change `me` (pulls and deletions); the peer does its own.
fn apply(steps: &[Step], me: &mut Store, other: &Store, now: i64) {
    for step in steps {
        let id = [step.id.clone()];
        match (step.kind, step.action) {
            (EntryKind::Folder, Action::Pull) => {
                for f in other.folders_by_ids(&id).unwrap() {
                    me.apply_pulled_folder(&f).unwrap();
                }
            }
            (EntryKind::Note, Action::Pull) => {
                for n in other.notes_by_ids(&id).unwrap() {
                    me.apply_pulled_note(&n, step.keep_local_version, now)
                        .unwrap();
                }
            }
            (kind, Action::DeleteLocal) => {
                let at = deleted_at(other, &step.id);
                me.apply_deletion(kind, &step.id, at).unwrap();
            }
            (_, Action::Push | Action::DeletePeer) => {}
        }
    }
}

fn deleted_at(store: &Store, id: &str) -> i64 {
    store
        .sync_entries()
        .unwrap()
        .into_iter()
        .find(|e| e.id == id && e.deleted)
        .unwrap()
        .updated_at
}

/// One sync: both sides plan from the same starting state, then each applies its own changes
/// (folders before notes, so notes find their folder).
fn sync(a: &mut Store, b: &mut Store, last: Option<i64>, now: i64) {
    let mut steps_a = steps_for(a, b, last, "a", "b");
    let mut steps_b = steps_for(b, a, last, "b", "a");
    steps_a.sort_by_key(|s| s.kind == EntryKind::Note);
    steps_b.sort_by_key(|s| s.kind == EntryKind::Note);
    let (a_before, b_before) = (snapshot(a), snapshot(b));
    apply(&steps_a, a, &b_before, now);
    apply(&steps_b, b, &a_before, now);
}

fn snapshot(store: &Store) -> Store {
    let mut copy = Store::open_in_memory().unwrap();
    let backup = store.snapshot("test", 0).unwrap();
    copy.merge_backup(&backup).unwrap();
    for entry in store
        .sync_entries()
        .unwrap()
        .into_iter()
        .filter(|e| e.deleted)
    {
        copy.apply_deletion(entry.kind, &entry.id, entry.updated_at)
            .unwrap();
    }
    copy
}

fn converged(a: &Store, b: &Store) -> bool {
    let key = |s: &Store| {
        let mut e: Vec<_> = s
            .sync_entries()
            .unwrap()
            .into_iter()
            .map(|e| (e.kind, e.id, e.updated_at, e.deleted))
            .collect();
        e.sort();
        e
    };
    key(a) == key(b)
}

#[test]
fn first_sync_copies_both_ways_and_a_second_one_does_nothing() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.create_folder("f", "Work", 5).unwrap();
    a.save_note(&note("n1", "from a"), 10).unwrap();
    b.save_note(&note("n2", "from b"), 11).unwrap();
    sync(&mut a, &mut b, None, 100);
    assert!(converged(&a, &b));
    assert_eq!(b.note("n1").unwrap().unwrap().title, "from a");
    assert_eq!(a.folders().unwrap().len(), 1);
    assert_eq!(b.folders().unwrap().len(), 1);
    assert!(steps_for(&a, &b, Some(100), "a", "b").is_empty());
}

#[test]
fn newest_edit_wins_and_the_other_copy_is_kept_as_a_version() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.save_note(&note("n", "start"), 10).unwrap();
    sync(&mut a, &mut b, None, 20);
    a.save_note(&note("n", "a edit"), 100).unwrap();
    b.save_note(&note("n", "b edit"), 200).unwrap();
    sync(&mut a, &mut b, Some(20), 300);
    assert!(converged(&a, &b));
    assert_eq!(a.note("n").unwrap().unwrap().title, "b edit");
    assert!(a.versions("n").unwrap().iter().any(|v| v.title == "a edit"));
}

#[test]
fn a_deletion_reaches_the_other_device_and_stays_deleted() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.save_note(&note("n", "x"), 10).unwrap();
    a.create_folder("f", "Work", 10).unwrap();
    sync(&mut a, &mut b, None, 20);
    a.delete_forever("n", 100).unwrap();
    a.delete_folder("f", 100).unwrap();
    sync(&mut a, &mut b, Some(20), 110);
    assert!(b.note("n").unwrap().is_none());
    assert!(b.folders().unwrap().is_empty());
    assert!(converged(&a, &b));
    sync(&mut a, &mut b, Some(110), 120);
    assert!(a.note("n").unwrap().is_none());
}

#[test]
fn an_edit_after_the_deletion_brings_the_note_back() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.save_note(&note("n", "x"), 10).unwrap();
    sync(&mut a, &mut b, None, 20);
    a.delete_forever("n", 100).unwrap();
    b.save_note(&note("n", "edited later"), 150).unwrap();
    sync(&mut a, &mut b, Some(20), 200);
    assert_eq!(a.note("n").unwrap().unwrap().title, "edited later");
    assert!(converged(&a, &b));
}

#[test]
fn trashing_and_organizing_sync_like_edits() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.save_note(&note("n", "x"), 10).unwrap();
    sync(&mut a, &mut b, None, 20);
    b.set_pinned(&["n".to_string()], true, 50).unwrap();
    b.move_to_trash("n", 60).unwrap();
    sync(&mut a, &mut b, Some(20), 70);
    let n = a.note("n").unwrap().unwrap();
    assert!(n.pinned && n.is_trashed());
}

#[test]
fn folder_in_a_note_survives_the_trip() {
    let mut a = Store::open_in_memory().unwrap();
    let mut b = Store::open_in_memory().unwrap();
    a.create_folder("f", "Work", 5).unwrap();
    a.save_note(&note("n", "x"), 10).unwrap();
    a.set_folder(&["n".to_string()], Some("f"), 11).unwrap();
    sync(&mut a, &mut b, None, 20);
    assert_eq!(
        b.note("n").unwrap().unwrap().folder_id.as_deref(),
        Some("f")
    );
}
