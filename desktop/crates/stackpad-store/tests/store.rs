//! Storage behavior on an in-memory database.

use stackpad_core::block::{Block, DividerBlock, ImageBlock, TextBlock, TextLevel, TextSize};
use stackpad_core::history::{INTERVAL_MS, MAX_VERSIONS};
use stackpad_core::sync_model::EntryKind;
use stackpad_core::trash::RETENTION_DAYS;
use stackpad_core::{BackupFile, Folder, Note};
use stackpad_store::Store;

const DAY_MS: i64 = 24 * 60 * 60 * 1000;

fn text(id: &str, body: &str) -> Block {
    Block::Text(TextBlock {
        id: id.into(),
        level: TextLevel::Paragraph,
        text: body.into(),
        spans: Vec::new(),
        size: TextSize::Normal,
    })
}

fn note(id: &str, title: &str, body: &str) -> Note {
    Note {
        id: id.into(),
        title: title.into(),
        blocks: vec![text("b1", body)],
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

fn store() -> Store {
    Store::open_in_memory().unwrap()
}

#[test]
fn a_saved_note_reads_back_with_the_save_time() {
    let mut store = store();
    let mut saved = note("n1", "Title", "Body");
    saved.tags = vec!["a".into(), "b".into()];
    saved.pinned = true;
    store.save_note(&saved, 500).unwrap();
    let read = store.note("n1").unwrap().unwrap();
    assert_eq!(read.updated_at, 500);
    assert_eq!(read.title, "Title");
    assert_eq!(read.tags, ["a", "b"]);
    assert!(read.pinned);
    assert_eq!(read.blocks, saved.blocks);
    assert!(store.note("missing").unwrap().is_none());
}

#[test]
fn lists_separate_active_archived_and_trashed_notes() {
    let mut store = store();
    for (id, at) in [("a", 10), ("b", 30), ("c", 20)] {
        store.save_note(&note(id, id, "x"), at).unwrap();
    }
    store.set_archived(&["c".to_string()], true, 40).unwrap();
    store.move_to_trash("a", 99).unwrap();
    let active: Vec<_> = store
        .active_notes()
        .unwrap()
        .into_iter()
        .map(|n| n.id)
        .collect();
    assert_eq!(active, ["b"]);
    assert_eq!(store.archived_notes().unwrap()[0].id, "c");
    assert_eq!(store.trashed_notes().unwrap()[0].id, "a");
    store.restore_from_trash("a", 100).unwrap();
    assert_eq!(store.active_notes().unwrap().len(), 2);
}

#[test]
fn preview_is_flattened_and_a_locked_note_has_none() {
    let mut store = store();
    store.save_note(&note("n1", "T", "one\n\n two"), 5).unwrap();
    let mut secret = note("n2", "S", "secret");
    secret.locked = true;
    store.save_note(&secret, 4).unwrap();
    let list = store.active_notes().unwrap();
    assert_eq!(list[0].preview, "one two");
    assert_eq!(list[1].preview, "");
}

#[test]
fn search_needs_every_word_and_shows_a_snippet() {
    let mut store = store();
    store
        .save_note(&note("n1", "Shopping", "buy milk and eggs"), 2)
        .unwrap();
    store
        .save_note(&note("n2", "Other", "buy bread"), 1)
        .unwrap();
    let hits = store.search("milk EGGS").unwrap();
    assert_eq!(hits.len(), 1);
    assert_eq!(hits[0].id, "n1");
    assert_eq!(store.search("   ").unwrap().len(), 2);
    assert!(store.search("zebra").unwrap().is_empty());
}

#[test]
fn search_also_looks_in_tags() {
    let mut store = store();
    let mut tagged = note("n1", "A", "x");
    tagged.tags = vec!["travel".into()];
    store.save_note(&tagged, 1).unwrap();
    assert_eq!(store.search("travel").unwrap().len(), 1);
}

#[test]
fn tag_counts_use_only_the_main_list() {
    let mut store = store();
    for (id, tags) in [("a", vec!["x", "y"]), ("b", vec!["x"]), ("c", vec!["z"])] {
        let mut n = note(id, id, "t");
        n.tags = tags.into_iter().map(String::from).collect();
        store.save_note(&n, 1).unwrap();
    }
    store.move_to_trash("c", 5).unwrap();
    let counts = store.tag_counts().unwrap();
    assert_eq!(counts[0].tag, "x");
    assert_eq!(counts[0].count, 2);
    assert_eq!(counts.len(), 2);
}

#[test]
fn history_keeps_the_old_state_but_not_more_than_every_ten_minutes() {
    let mut store = store();
    store.save_note(&note("n", "T", "v1"), 1_000).unwrap();
    assert!(store.versions("n").unwrap().is_empty());
    store.save_note(&note("n", "T", "v2"), 2_000).unwrap();
    let versions = store.versions("n").unwrap();
    assert_eq!(versions.len(), 1);
    assert_eq!(versions[0].blocks, vec![text("b1", "v1")]);
    assert_eq!(versions[0].saved_at, 1_000);
    // Too soon after the last kept version.
    store
        .save_note(&note("n", "T", "v3"), 2_000 + INTERVAL_MS - 1)
        .unwrap();
    assert_eq!(store.versions("n").unwrap().len(), 1);
    // Old enough now.
    store
        .save_note(&note("n", "T", "v4"), 2_000 + INTERVAL_MS)
        .unwrap();
    assert_eq!(store.versions("n").unwrap().len(), 2);
}

#[test]
fn unchanged_saves_make_no_version() {
    let mut store = store();
    store.save_note(&note("n", "T", "same"), 1).unwrap();
    store
        .save_note(&note("n", "T", "same"), 10 * INTERVAL_MS)
        .unwrap();
    assert!(store.versions("n").unwrap().is_empty());
}

#[test]
fn only_the_newest_twenty_versions_are_kept() {
    let mut store = store();
    let mut now = 0;
    for i in 0..30 {
        store
            .save_note(&note("n", "T", &format!("v{i}")), now)
            .unwrap();
        now += INTERVAL_MS;
    }
    let versions = store.versions("n").unwrap();
    assert_eq!(versions.len(), MAX_VERSIONS);
    assert_eq!(versions[0].blocks, vec![text("b1", "v28")]);
}

#[test]
fn keeping_a_version_now_skips_duplicates() {
    let mut store = store();
    store.save_note(&note("n", "T", "x"), 1).unwrap();
    store.keep_version_now("n", 2).unwrap();
    store.keep_version_now("n", 3).unwrap();
    assert_eq!(store.versions("n").unwrap().len(), 1);
}

#[test]
fn trash_lifecycle_purge_and_empty() {
    let mut store = store();
    for id in ["old", "recent", "kept"] {
        store.save_note(&note(id, id, "x"), 1).unwrap();
    }
    let now = 100 * DAY_MS;
    store
        .move_to_trash("old", now - (RETENTION_DAYS + 1) * DAY_MS)
        .unwrap();
    store.move_to_trash("recent", now - DAY_MS).unwrap();
    assert_eq!(store.purge_expired_trash(now).unwrap(), 1);
    assert!(store.note("old").unwrap().is_none());
    assert!(store.note("recent").unwrap().is_some());
    assert_eq!(store.empty_trash(now).unwrap(), 1);
    assert!(store.note("kept").unwrap().is_some());
}

#[test]
fn deleting_forever_also_removes_the_history() {
    let mut store = store();
    store.save_note(&note("n", "T", "v1"), 1).unwrap();
    store.save_note(&note("n", "T", "v2"), 2).unwrap();
    store.delete_forever("n", 3).unwrap();
    assert!(store.note("n").unwrap().is_none());
    assert!(store.versions("n").unwrap().is_empty());
}

#[test]
fn folders_are_cleaned_sorted_and_deleting_one_frees_its_notes() {
    let mut store = store();
    assert!(store.create_folder("f0", "   ", 1).unwrap().is_none());
    let work = store
        .create_folder("f1", "  Work   stuff ", 1)
        .unwrap()
        .unwrap();
    assert_eq!(work.name, "Work stuff");
    store.create_folder("f2", "archive", 2).unwrap();
    let names: Vec<_> = store
        .folders()
        .unwrap()
        .into_iter()
        .map(|f| f.name)
        .collect();
    assert_eq!(names, ["archive", "Work stuff"]);

    store.save_note(&note("n", "T", "x"), 1).unwrap();
    store.set_folder(&["n".to_string()], Some("f1"), 5).unwrap();
    assert_eq!(
        store.note("n").unwrap().unwrap().folder_id.as_deref(),
        Some("f1")
    );
    assert!(store.rename_folder("f1", "Projects", 6).unwrap());
    assert!(!store.rename_folder("nope", "X", 6).unwrap());
    store.delete_folder("f1", 7).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().folder_id, None);
    assert_eq!(store.folders().unwrap().len(), 1);
}

#[test]
fn used_media_names_cover_notes_and_versions() {
    let mut store = store();
    let mut n = note("n", "T", "x");
    n.blocks.push(Block::Image(ImageBlock {
        id: "i".into(),
        file_name: "a.jpg".into(),
        caption: String::new(),
        original_file_name: None,
    }));
    store.save_note(&n, 1).unwrap();
    let mut changed = note("n", "T", "y");
    changed
        .blocks
        .push(Block::Divider(DividerBlock { id: "d".into() }));
    store.save_note(&changed, 2).unwrap();
    // The image is gone from the note but still in the kept version.
    assert!(store.used_media_names().unwrap().contains("a.jpg"));
}

#[test]
fn snapshot_and_merge_round_trip_between_two_stores() {
    let mut from = store();
    from.create_folder("f1", "Work", 1).unwrap();
    let mut n = note("n1", "Hello", "body");
    n.folder_id = Some("f1".into());
    from.save_note(&n, 10).unwrap();
    let backup = from.snapshot("test", 99).unwrap();
    assert_eq!(backup.notes.len(), 1);

    let mut into = store();
    let result = into.merge_backup(&backup).unwrap();
    assert_eq!(
        (
            result.summary.added,
            result.summary.updated,
            result.summary.skipped
        ),
        (1, 0, 0)
    );
    let copy = into.note("n1").unwrap().unwrap();
    assert_eq!(copy.updated_at, 10);
    assert_eq!(copy.folder_id.as_deref(), Some("f1"));

    // Same backup again: nothing is newer.
    let again = into.merge_backup(&backup).unwrap();
    assert_eq!(
        (
            again.summary.added,
            again.summary.updated,
            again.summary.skipped
        ),
        (0, 0, 1)
    );

    // A strictly newer note replaces; an older one is skipped.
    let mut newer: BackupFile = backup.clone();
    newer.notes[0].updated_at = 20;
    newer.notes[0].title = "Edited".into();
    assert_eq!(into.merge_backup(&newer).unwrap().summary.updated, 1);
    assert_eq!(into.note("n1").unwrap().unwrap().title, "Edited");
    assert_eq!(into.merge_backup(&backup).unwrap().summary.skipped, 1);
    assert_eq!(into.note("n1").unwrap().unwrap().title, "Edited");
}

#[test]
fn merging_drops_unknown_folders_and_reports_media() {
    let mut store = store();
    let mut n = note("n1", "T", "x");
    n.folder_id = Some("ghost".into());
    n.blocks.push(Block::Image(ImageBlock {
        id: "i".into(),
        file_name: "p.jpg".into(),
        caption: String::new(),
        original_file_name: Some("p-orig.jpg".into()),
    }));
    let backup = BackupFile {
        format_version: 1,
        app_version: String::new(),
        created_at: 0,
        folders: Vec::new(),
        notes: vec![n],
    };
    let result = store.merge_backup(&backup).unwrap();
    assert_eq!(result.media, ["p.jpg", "p-orig.jpg"]);
    assert_eq!(store.note("n1").unwrap().unwrap().folder_id, None);
}

#[test]
fn a_database_file_keeps_its_notes_after_reopening() {
    let dir = std::env::temp_dir().join(format!("stackpad-store-test-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let path = dir.join("notes.db");
    {
        let mut store = Store::open(&path).unwrap();
        store.save_note(&note("n1", "Kept", "body"), 7).unwrap();
    }
    let reopened = Store::open(&path).unwrap();
    assert_eq!(reopened.note("n1").unwrap().unwrap().title, "Kept");
    drop(reopened);
    std::fs::remove_dir_all(&dir).ok();
}

#[test]
fn organizing_a_note_counts_as_an_edit() {
    let mut store = store();
    store.save_note(&note("n", "T", "x"), 10).unwrap();
    let ids = ["n".to_string()];
    store.set_pinned(&ids, true, 20).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 20);
    store.set_color("n", 2, 30).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 30);
    store.set_tags("n", &["a".to_string()], 40).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 40);
    store.move_to_trash("n", 50).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 50);
    store.restore_from_trash("n", 60).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 60);
}

#[test]
fn folders_remember_when_they_changed_and_deleting_one_edits_its_notes() {
    let mut store = store();
    store.create_folder("f1", "Work", 5).unwrap();
    store.save_note(&note("n", "T", "x"), 6).unwrap();
    store.set_folder(&["n".to_string()], Some("f1"), 7).unwrap();
    store.rename_folder("f1", "Jobs", 20).unwrap();
    assert_eq!(store.folders().unwrap()[0].updated_at, 20);
    store.delete_folder("f1", 30).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().updated_at, 30);
}

fn entry_of(store: &Store, id: &str) -> Option<(i64, bool)> {
    store
        .sync_entries()
        .unwrap()
        .into_iter()
        .find(|e| e.id == id)
        .map(|e| (e.updated_at, e.deleted))
}

#[test]
fn deletions_are_remembered_until_the_thing_comes_back() {
    let mut store = store();
    store.save_note(&note("n", "T", "x"), 10).unwrap();
    assert_eq!(entry_of(&store, "n"), Some((10, false)));
    store.delete_forever("n", 20).unwrap();
    assert_eq!(entry_of(&store, "n"), Some((20, true)));
    store.save_note(&note("n", "T", "y"), 30).unwrap();
    assert_eq!(entry_of(&store, "n"), Some((30, false)));

    store.create_folder("f", "Work", 1).unwrap();
    store.delete_folder("f", 40).unwrap();
    assert_eq!(entry_of(&store, "f"), Some((40, true)));
}

#[test]
fn emptying_and_purging_the_trash_leave_deletions_behind() {
    let mut store = store();
    for id in ["a", "b"] {
        store.save_note(&note(id, id, "x"), 1).unwrap();
        store.move_to_trash(id, 2).unwrap();
    }
    store.empty_trash(50).unwrap();
    assert_eq!(entry_of(&store, "a"), Some((50, true)));
    assert_eq!(entry_of(&store, "b"), Some((50, true)));
}

#[test]
fn old_deletions_are_forgotten() {
    let mut store = store();
    store.save_note(&note("n", "T", "x"), 1).unwrap();
    store.delete_forever("n", 10).unwrap();
    let now = 10 + 91 * DAY_MS;
    assert_eq!(store.purge_tombstones(now).unwrap(), 1);
    assert_eq!(entry_of(&store, "n"), None);
}

#[test]
fn a_pulled_note_keeps_its_time_and_can_keep_ours_as_a_version() {
    let mut store = store();
    store.save_note(&note("n", "Mine", "local"), 100).unwrap();
    let mut theirs = note("n", "Theirs", "remote");
    theirs.updated_at = 500;
    store.apply_pulled_note(&theirs, true, 600).unwrap();
    let kept = store.note("n").unwrap().unwrap();
    assert_eq!(kept.title, "Theirs");
    assert_eq!(kept.updated_at, 500);
    let versions = store.versions("n").unwrap();
    assert_eq!(versions.len(), 1);
    assert_eq!(versions[0].title, "Mine");

    let mut again = note("n", "Third", "x");
    again.updated_at = 700;
    store.apply_pulled_note(&again, false, 800).unwrap();
    assert_eq!(store.versions("n").unwrap().len(), 1);
}

#[test]
fn a_pulled_note_in_an_unknown_folder_loses_the_folder() {
    let mut store = store();
    let mut incoming = note("n", "T", "x");
    incoming.folder_id = Some("gone".into());
    store.apply_pulled_note(&incoming, false, 1).unwrap();
    assert_eq!(store.note("n").unwrap().unwrap().folder_id, None);
}

#[test]
fn applying_a_deletion_removes_the_thing_and_keeps_the_peers_time() {
    let mut store = store();
    store.create_folder("f", "Work", 1).unwrap();
    store.save_note(&note("n", "T", "x"), 2).unwrap();
    store.set_folder(&["n".to_string()], Some("f"), 3).unwrap();
    store.apply_deletion(EntryKind::Folder, "f", 90).unwrap();
    assert_eq!(entry_of(&store, "f"), Some((90, true)));
    let n = store.note("n").unwrap().unwrap();
    assert_eq!((n.folder_id, n.updated_at), (None, 3));
    store.apply_deletion(EntryKind::Note, "n", 95).unwrap();
    assert!(store.note("n").unwrap().is_none());
    assert_eq!(entry_of(&store, "n"), Some((95, true)));
}

#[test]
fn a_pulled_folder_replaces_ours() {
    let mut store = store();
    store.create_folder("f", "Old", 1).unwrap();
    store
        .apply_pulled_folder(&Folder {
            id: "f".into(),
            name: "New".into(),
            created_at: 1,
            updated_at: 9,
        })
        .unwrap();
    let folders = store.folders().unwrap();
    assert_eq!(
        (folders[0].name.as_str(), folders[0].updated_at),
        ("New", 9)
    );
}
