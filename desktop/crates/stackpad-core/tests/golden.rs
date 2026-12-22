//! The golden file is JSON in the phone's exact spelling. Reading it and writing it back must give
//! the same JSON, so the desktop app and the phone keep understanding each other.

use serde_json::Value;
use stackpad_core::backup::{
    MergeDecision, decide, decode_blocks, encode_blocks, is_safe_media_name, is_supported_version,
};
use stackpad_core::block::{Block, SpanType, TextLevel, TextSize};
use stackpad_core::utf16;
use stackpad_core::{BackupFile, Note};

const GOLDEN: &str = include_str!("fixtures/backup.json");

fn json(text: &str) -> Value {
    serde_json::from_str(text).expect("valid JSON")
}

#[test]
fn golden_backup_round_trips_unchanged() {
    let backup = BackupFile::parse(GOLDEN).expect("the golden file parses");
    assert_eq!(json(&backup.to_json()), json(GOLDEN));
}

#[test]
fn golden_backup_has_every_block_kind() {
    let backup = BackupFile::parse(GOLDEN).unwrap();
    let blocks = &backup.notes[0].blocks;
    assert_eq!(blocks.len(), 12);
    assert!(matches!(blocks[0], Block::Text(_)));
    assert!(matches!(blocks[10], Block::Code(_)));
    assert!(matches!(blocks[11], Block::Divider(_)));
    assert_eq!(backup.folders[0].name, "Work");
    assert_eq!(backup.notes[1].trashed_at, Some(1796300000000));
}

#[test]
fn spans_are_utf16_offsets_into_the_text() {
    let backup = BackupFile::parse(GOLDEN).unwrap();
    let Block::Text(text) = &backup.notes[0].blocks[0] else {
        panic!("first block is text");
    };
    // "Hello 😀 world": the emoji takes two UTF-16 units, so "world" starts at offset 9.
    let world = text
        .spans
        .iter()
        .find(|s| s.kind == SpanType::FontMono)
        .unwrap();
    let start = utf16::byte_index(&text.text, world.start).unwrap();
    let end = utf16::byte_index(&text.text, world.end).unwrap();
    assert_eq!(&text.text[start..end], "world");
}

#[test]
fn missing_optional_fields_use_defaults() {
    let note: Note = serde_json::from_str(r#"{"id":"x"}"#).unwrap();
    assert_eq!(note.title, "");
    assert!(note.blocks.is_empty());
    assert!(!note.pinned && !note.locked && !note.archived);
    assert_eq!(note.folder_id, None);

    let blocks = decode_blocks(r#"[{"type":"text","id":"t"}]"#);
    let Block::Text(text) = &blocks[0] else {
        panic!("a text block")
    };
    assert_eq!(text.level, TextLevel::Paragraph);
    assert_eq!(text.size, TextSize::Normal);
    assert!(text.spans.is_empty());
}

#[test]
fn unknown_fields_are_ignored() {
    let backup = BackupFile::parse(
        r#"{"formatVersion":1,"future":{"a":1},"notes":[{"id":"n","extra":true}]}"#,
    )
    .unwrap();
    assert_eq!(backup.notes[0].id, "n");
}

#[test]
fn every_span_type_uses_the_phones_spelling() {
    let names = [
        "BOLD",
        "ITALIC",
        "UNDERLINE",
        "H1",
        "H2",
        "H3",
        "FONT_SERIF",
        "FONT_MONO",
        "FONT_HANDWRITING",
        "HIGHLIGHT_1",
        "HIGHLIGHT_2",
        "HIGHLIGHT_3",
        "HIGHLIGHT_4",
        "HIGHLIGHT_5",
        "HIGHLIGHT_6",
        "LINE_TIGHT",
        "LINE_RELAXED",
        "LINE_LOOSE",
        "STRIKE",
        "COLOR_1",
        "COLOR_2",
        "COLOR_3",
        "COLOR_4",
        "COLOR_5",
        "COLOR_6",
    ];
    for name in names {
        let kind: SpanType = serde_json::from_str(&format!("\"{name}\"")).unwrap();
        assert_eq!(serde_json::to_string(&kind).unwrap(), format!("\"{name}\""));
    }
}

#[test]
fn every_list_kind_uses_the_phones_spelling() {
    let names = [
        "BULLET",
        "NUMBERED",
        "LETTERED",
        "BULLET_HOLLOW",
        "BULLET_SQUARE",
        "UPPER_ALPHA",
        "UPPER_ROMAN",
        "LOWER_ROMAN",
        "GREEK",
        "CHECKBOX",
    ];
    for name in names {
        let text = format!(r#"[{{"type":"list","id":"l","kind":"{name}","items":[]}}]"#);
        assert_eq!(json(&encode_blocks(&decode_blocks(&text))), json(&text));
    }
}

#[test]
fn unreadable_blocks_decode_to_an_empty_list() {
    assert!(decode_blocks("not json").is_empty());
    assert!(decode_blocks(r#"[{"type":"hologram","id":"x"}]"#).is_empty());
}

#[test]
fn media_file_names_cover_pictures_audio_and_links_without_repeats() {
    let backup = BackupFile::parse(GOLDEN).unwrap();
    assert_eq!(
        backup.notes[0].media_file_names(),
        ["pic-1.jpg", "pic-1-orig.jpg", "voice-1.m4a", "icon-1.png"]
    );
}

#[test]
fn text_that_is_not_a_backup_is_an_error() {
    assert!(BackupFile::parse("hello").is_err());
    assert!(BackupFile::parse(r#"{"notes":[]}"#).is_err());
}

#[test]
fn backup_versions() {
    assert!(is_supported_version(1));
    assert!(!is_supported_version(0));
    assert!(!is_supported_version(2));
}

#[test]
fn media_names_cannot_escape_the_media_folder() {
    assert!(is_safe_media_name("pic-1.jpg"));
    assert!(is_safe_media_name("a"));
    assert!(!is_safe_media_name(""));
    assert!(!is_safe_media_name(".hidden"));
    assert!(!is_safe_media_name("../evil"));
    assert!(!is_safe_media_name("a/b.jpg"));
    assert!(!is_safe_media_name("a\\b.jpg"));
    assert!(!is_safe_media_name("a..b"));
    assert!(!is_safe_media_name(&"a".repeat(101)));
}

#[test]
fn restore_never_overwrites_newer_edits() {
    assert_eq!(decide(None, 5), MergeDecision::Add);
    assert_eq!(decide(Some(5), 6), MergeDecision::Replace);
    assert_eq!(decide(Some(5), 5), MergeDecision::Skip);
    assert_eq!(decide(Some(6), 5), MergeDecision::Skip);
}

#[test]
fn search_text_skips_blank_blocks_and_locked_notes() {
    let backup = BackupFile::parse(GOLDEN).unwrap();
    let text = backup.notes[0].search_text();
    assert!(text.starts_with("Hello 😀 world\nSecond line\none\ntwo\nTo do\nship\nrest"));
    assert!(text.contains("a b\n1 =A2*2"));
    assert!(text.contains("Example https://example.com"));
    assert!(!text.contains("pic-1.jpg"));
    let mut locked = backup.notes[0].clone();
    locked.locked = true;
    assert_eq!(locked.search_text(), "");
}
