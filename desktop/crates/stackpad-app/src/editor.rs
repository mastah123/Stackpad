//! Editing a note: the rows the window shows for it, and the changes the window can make.
//! No window code here, so it is all tested.

use stackpad_core::block::{
    Block, ChecklistBlock, ChecklistItem, CodeBlock, DividerBlock, ListBlock, ListItem, ListKind,
    QuoteBlock, TextBlock, TextLevel, TextSize, TextSpan,
};
use stackpad_core::{Note, tags, utf16};

use crate::format;

/// How a row is drawn. The numbers are what `ui/app.slint` switches on.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RowKind {
    Paragraph = 0,
    Heading1 = 1,
    Heading2 = 2,
    Heading3 = 3,
    ListItem = 4,
    CheckItem = 5,
    CheckTitle = 6,
    Quote = 7,
    Code = 8,
    /// Read-only text about something this version cannot edit (picture, recording, link...).
    Notice = 9,
    Divider = 10,
    AddItem = 11,
    /// A row of a table, read-only.
    TableRow = 12,
}

/// The item number of a checklist title.
pub const TITLE_ITEM: i32 = -1;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Row {
    pub kind: RowKind,
    pub block: usize,
    /// Index inside the block, or [`TITLE_ITEM`].
    pub item: i32,
    pub text: String,
    pub checked: bool,
    pub indent: u8,
    /// The marker in front of a list item (`•`, `2.`, `☐`...).
    pub marker: String,
    /// The first row of its block (it carries the block's move and delete buttons).
    pub first: bool,
}

/// Kinds of block the window can add.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NewBlock {
    Text = 0,
    Bullets = 1,
    Numbered = 2,
    Checklist = 3,
    Quote = 4,
    Code = 5,
    Divider = 6,
}

impl NewBlock {
    pub fn from_index(index: i32) -> Option<NewBlock> {
        Some(match index {
            0 => NewBlock::Text,
            1 => NewBlock::Bullets,
            2 => NewBlock::Numbered,
            3 => NewBlock::Checklist,
            4 => NewBlock::Quote,
            5 => NewBlock::Code,
            6 => NewBlock::Divider,
            _ => return None,
        })
    }
}

fn roman(mut number: u32, upper: bool) -> String {
    const PARTS: [(u32, &str); 13] = [
        (1000, "m"),
        (900, "cm"),
        (500, "d"),
        (400, "cd"),
        (100, "c"),
        (90, "xc"),
        (50, "l"),
        (40, "xl"),
        (10, "x"),
        (9, "ix"),
        (5, "v"),
        (4, "iv"),
        (1, "i"),
    ];
    let mut out = String::new();
    for (value, text) in PARTS {
        while number >= value {
            out.push_str(text);
            number -= value;
        }
    }
    if upper { out.to_uppercase() } else { out }
}

fn letters(number: u32, upper: bool) -> String {
    let base = if upper { b'A' } else { b'a' };
    ((base + ((number - 1) % 26) as u8) as char).to_string()
}

fn marker(kind: ListKind, number: u32, checked: bool) -> String {
    const GREEK: [char; 24] = [
        'α', 'β', 'γ', 'δ', 'ε', 'ζ', 'η', 'θ', 'ι', 'κ', 'λ', 'μ', 'ν', 'ξ', 'ο', 'π', 'ρ', 'σ',
        'τ', 'υ', 'φ', 'χ', 'ψ', 'ω',
    ];
    match kind {
        ListKind::Bullet => "•".into(),
        ListKind::BulletHollow => "◦".into(),
        ListKind::BulletSquare => "▪".into(),
        ListKind::Numbered => format!("{number}."),
        ListKind::Lettered => format!("{}.", letters(number, false)),
        ListKind::UpperAlpha => format!("{}.", letters(number, true)),
        ListKind::LowerRoman => format!("{}.", roman(number, false)),
        ListKind::UpperRoman => format!("{}.", roman(number, true)),
        ListKind::Greek => format!("{}.", GREEK[(number as usize - 1) % GREEK.len()]),
        ListKind::Checkbox => (if checked { "☑" } else { "☐" }).into(),
    }
}

fn row(kind: RowKind, block: usize, item: i32, text: &str) -> Row {
    Row {
        kind,
        block,
        item,
        text: text.to_string(),
        checked: false,
        indent: 0,
        marker: String::new(),
        first: false,
    }
}

/// The rows of a note, top to bottom. A locked note gives one notice.
pub fn rows(note: &Note) -> Vec<Row> {
    if note.locked {
        return vec![Row {
            first: true,
            ..row(
                RowKind::Notice,
                0,
                0,
                "This note is locked on your phone. Opening locked notes on the computer is not available yet.",
            )
        }];
    }
    let mut out = Vec::new();
    for (index, block) in note.blocks.iter().enumerate() {
        let start = out.len();
        match block {
            Block::Text(text) => out.push(row(
                match text.level {
                    TextLevel::Paragraph => RowKind::Paragraph,
                    TextLevel::H1 => RowKind::Heading1,
                    TextLevel::H2 => RowKind::Heading2,
                    TextLevel::H3 => RowKind::Heading3,
                },
                index,
                0,
                &text.text,
            )),
            Block::List(list) => {
                let mut counters = [0u32; 5];
                for (item_index, item) in list.items.iter().enumerate() {
                    let level = usize::from(item.indent.min(4));
                    counters[level] += 1;
                    counters[level + 1..].fill(0);
                    let mut r = row(
                        if list.kind == ListKind::Checkbox {
                            RowKind::CheckItem
                        } else {
                            RowKind::ListItem
                        },
                        index,
                        item_index as i32,
                        &item.text,
                    );
                    r.checked = item.checked;
                    r.indent = level as u8;
                    r.marker = marker(list.kind, counters[level], item.checked);
                    out.push(r);
                }
                out.push(row(RowKind::AddItem, index, list.items.len() as i32, ""));
            }
            Block::Checklist(list) => {
                out.push(row(RowKind::CheckTitle, index, TITLE_ITEM, &list.title));
                for (item_index, item) in list.items.iter().enumerate() {
                    let mut r = row(RowKind::CheckItem, index, item_index as i32, &item.text);
                    r.checked = item.checked;
                    r.marker = (if item.checked { "☑" } else { "☐" }).into();
                    out.push(r);
                }
                out.push(row(RowKind::AddItem, index, list.items.len() as i32, ""));
            }
            Block::Image(_) => out.push(row(
                RowKind::Notice,
                index,
                0,
                "[Picture] Pictures can be edited on your phone.",
            )),
            Block::Sheet(sheet) => {
                for cells in &sheet.cells {
                    out.push(row(RowKind::TableRow, index, 0, &cells.join("  |  ")));
                }
            }
            Block::Audio(audio) => out.push(row(
                RowKind::Notice,
                index,
                0,
                &format!("[Recording {}]", format::duration(audio.duration_ms)),
            )),
            Block::Link(link) => {
                let title = if link.title.is_empty() {
                    &link.url
                } else {
                    &link.title
                };
                out.push(row(
                    RowKind::Notice,
                    index,
                    0,
                    &format!("[Link] {title}\n{}", link.url),
                ));
            }
            Block::Prompt(prompt) => out.push(row(RowKind::Quote, index, 0, &prompt.text)),
            Block::Quote(quote) => out.push(row(RowKind::Quote, index, 0, &quote.text)),
            Block::Code(code) => out.push(row(RowKind::Code, index, 0, &code.text)),
            Block::Divider(_) => out.push(row(RowKind::Divider, index, 0, "")),
        }
        if let Some(first) = out.get_mut(start) {
            first.first = true;
        } else {
            // A table without rows still needs its buttons.
            let mut r = row(RowKind::Notice, index, 0, "[Empty table]");
            r.first = true;
            out.push(r);
        }
    }
    out
}

/// Moves a span's offset through an edit that replaced `[prefix, old_len - suffix)` of the old
/// text by `new_len - prefix - suffix` new units. `is_end` decides which side an offset inside
/// the replaced part falls on.
fn map_offset(
    pos: usize,
    prefix: usize,
    old_len: usize,
    new_len: usize,
    suffix: usize,
    is_end: bool,
) -> usize {
    if pos <= prefix {
        pos
    } else if pos >= old_len - suffix {
        pos + new_len - old_len
    } else if is_end {
        new_len - suffix
    } else {
        prefix
    }
}

/// Keeps formatting in place when the text of a block is edited: spans before the edit stay,
/// spans after it move, spans that lose all their text are dropped.
fn fit_spans(spans: &mut Vec<TextSpan>, old: &str, new: &str) {
    if spans.is_empty() {
        return;
    }
    let (old_units, new_units): (Vec<u16>, Vec<u16>) =
        (old.encode_utf16().collect(), new.encode_utf16().collect());
    let prefix = old_units
        .iter()
        .zip(&new_units)
        .take_while(|(a, b)| a == b)
        .count();
    let max_suffix = old_units.len().min(new_units.len()) - prefix;
    let suffix = old_units
        .iter()
        .rev()
        .zip(new_units.iter().rev())
        .take(max_suffix)
        .take_while(|(a, b)| a == b)
        .count();
    let (old_len, new_len) = (old_units.len(), new_units.len());
    for span in spans.iter_mut() {
        span.start = map_offset(span.start, prefix, old_len, new_len, suffix, false);
        span.end = map_offset(span.end, prefix, old_len, new_len, suffix, true);
    }
    spans.retain(|span| span.end > span.start);
    debug_assert!(spans.iter().all(|s| s.end <= utf16::len(new)));
}

/// Sets the text of a block, or of one item or the title of a checklist. Out-of-range positions
/// and blocks without text are ignored.
pub fn set_text(note: &mut Note, block: usize, item: i32, text: &str) {
    let Some(block) = note.blocks.get_mut(block) else {
        return;
    };
    match block {
        Block::Text(b) => {
            let old = std::mem::replace(&mut b.text, text.to_string());
            fit_spans(&mut b.spans, &old, text);
        }
        Block::Quote(b) => b.text = text.to_string(),
        Block::Code(b) => b.text = text.to_string(),
        Block::Prompt(b) => b.text = text.to_string(),
        Block::List(b) => {
            if let Some(i) = b.items.get_mut(item.max(0) as usize) {
                let old = std::mem::replace(&mut i.text, text.to_string());
                fit_spans(&mut i.spans, &old, text);
            }
        }
        Block::Checklist(b) if item == TITLE_ITEM => b.title = text.to_string(),
        Block::Checklist(b) => {
            if let Some(i) = b.items.get_mut(item.max(0) as usize) {
                i.text = text.to_string();
            }
        }
        _ => {}
    }
}

/// Ticks or unticks a checklist item (or an item of a checkbox list).
pub fn toggle(note: &mut Note, block: usize, item: usize) {
    match note.blocks.get_mut(block) {
        Some(Block::Checklist(b)) => {
            if let Some(i) = b.items.get_mut(item) {
                i.checked = !i.checked;
            }
        }
        Some(Block::List(b)) if b.kind == ListKind::Checkbox => {
            if let Some(i) = b.items.get_mut(item) {
                i.checked = !i.checked;
            }
        }
        _ => {}
    }
}

/// Adds an empty item at the end of a list or checklist. `id` must be new.
pub fn add_item(note: &mut Note, block: usize, id: String) {
    match note.blocks.get_mut(block) {
        Some(Block::List(b)) => {
            let indent = b.items.last().map_or(0, |i| i.indent);
            b.items.push(ListItem {
                id,
                text: String::new(),
                checked: false,
                indent,
                spans: Vec::new(),
            });
        }
        Some(Block::Checklist(b)) => b.items.push(ChecklistItem {
            id,
            text: String::new(),
            checked: false,
            due_date: None,
        }),
        _ => {}
    }
}

/// Removes an item. A list left without items is removed with its block.
pub fn remove_item(note: &mut Note, block: usize, item: usize) {
    let empty = match note.blocks.get_mut(block) {
        Some(Block::List(b)) if item < b.items.len() => {
            b.items.remove(item);
            b.items.is_empty()
        }
        Some(Block::Checklist(b)) if item < b.items.len() => {
            b.items.remove(item);
            false
        }
        _ => false,
    };
    if empty {
        note.blocks.remove(block);
    }
}

/// Moves a block up (`-1`) or down (`1`). Returns its new position, or `None` at the end.
pub fn move_block(note: &mut Note, block: usize, delta: i32) -> Option<usize> {
    let target = block.checked_add_signed(delta as isize)?;
    if block >= note.blocks.len() || target >= note.blocks.len() {
        return None;
    }
    note.blocks.swap(block, target);
    Some(target)
}

pub fn delete_block(note: &mut Note, block: usize) {
    if block < note.blocks.len() {
        note.blocks.remove(block);
    }
}

/// Paragraph, then heading 1, 2 and 3, then back to paragraph.
pub fn cycle_level(note: &mut Note, block: usize) {
    if let Some(Block::Text(b)) = note.blocks.get_mut(block) {
        b.level = match b.level {
            TextLevel::Paragraph => TextLevel::H1,
            TextLevel::H1 => TextLevel::H2,
            TextLevel::H2 => TextLevel::H3,
            TextLevel::H3 => TextLevel::Paragraph,
        };
    }
}

/// Adds an empty block at the end. `new_id` makes a fresh id each time it is called.
pub fn add_block(note: &mut Note, kind: NewBlock, new_id: &mut dyn FnMut() -> String) {
    let id = new_id();
    let item = |id: String| ListItem {
        id,
        text: String::new(),
        checked: false,
        indent: 0,
        spans: Vec::new(),
    };
    note.blocks.push(match kind {
        NewBlock::Text => Block::Text(TextBlock {
            id,
            level: TextLevel::Paragraph,
            text: String::new(),
            spans: Vec::new(),
            size: TextSize::Normal,
        }),
        NewBlock::Bullets | NewBlock::Numbered => Block::List(ListBlock {
            id,
            kind: if kind == NewBlock::Bullets {
                ListKind::Bullet
            } else {
                ListKind::Numbered
            },
            items: vec![item(new_id())],
        }),
        NewBlock::Checklist => Block::Checklist(ChecklistBlock {
            id,
            title: String::new(),
            items: vec![ChecklistItem {
                id: new_id(),
                text: String::new(),
                checked: false,
                due_date: None,
            }],
            auto_sort: false,
            hide_completed: false,
        }),
        NewBlock::Quote => Block::Quote(QuoteBlock {
            id,
            text: String::new(),
        }),
        NewBlock::Code => Block::Code(CodeBlock {
            id,
            text: String::new(),
        }),
        NewBlock::Divider => Block::Divider(DividerBlock { id }),
    });
}

/// A note with one empty paragraph.
pub fn new_note(id: String, block_id: String, now: i64) -> Note {
    let mut note = Note {
        id,
        title: String::new(),
        blocks: Vec::new(),
        pinned: false,
        created_at: now,
        updated_at: now,
        folder_id: None,
        tags: Vec::new(),
        color: 0,
        trashed_at: None,
        locked: false,
        archived: false,
    };
    add_block(&mut note, NewBlock::Text, &mut || block_id.clone());
    note
}

/// Tags from text like `work, ideas`, cleaned the same way as on the phone.
pub fn parse_tags(text: &str) -> Vec<String> {
    text.split(',')
        .fold(Vec::new(), |list, raw| tags::add(&list, raw))
}

#[cfg(test)]
mod tests {
    use super::*;
    use stackpad_core::block::SpanType;

    fn counter() -> impl FnMut() -> String {
        let mut n = 0;
        move || {
            n += 1;
            format!("id{n}")
        }
    }

    fn note_with(kinds: &[NewBlock]) -> Note {
        let mut note = new_note("n".into(), "b0".into(), 1);
        let mut ids = counter();
        for kind in kinds {
            add_block(&mut note, *kind, &mut ids);
        }
        note
    }

    #[test]
    fn a_new_note_has_one_empty_paragraph() {
        let note = new_note("n".into(), "b".into(), 5);
        let r = rows(&note);
        assert_eq!(r.len(), 1);
        assert_eq!(
            (r[0].kind, r[0].first, r[0].text.as_str()),
            (RowKind::Paragraph, true, "")
        );
    }

    #[test]
    fn every_block_kind_can_be_added_and_gets_rows() {
        let note = note_with(&[
            NewBlock::Bullets,
            NewBlock::Numbered,
            NewBlock::Checklist,
            NewBlock::Quote,
            NewBlock::Code,
            NewBlock::Divider,
        ]);
        let r = rows(&note);
        assert_eq!(r.iter().filter(|r| r.first).count(), note.blocks.len());
        assert!(r.iter().any(|r| r.kind == RowKind::AddItem));
        assert!(r.iter().any(|r| r.kind == RowKind::CheckTitle));
        let mut ids: Vec<_> = note.blocks.iter().map(|b| b.id().to_string()).collect();
        ids.sort();
        ids.dedup();
        assert_eq!(ids.len(), note.blocks.len());
    }

    #[test]
    fn set_text_works_for_blocks_items_and_titles() {
        let mut note = note_with(&[NewBlock::Bullets, NewBlock::Checklist]);
        set_text(&mut note, 0, 0, "hello");
        set_text(&mut note, 1, 0, "item");
        set_text(&mut note, 2, TITLE_ITEM, "Todo");
        set_text(&mut note, 2, 0, "buy");
        set_text(&mut note, 9, 0, "ignored");
        let texts: Vec<_> = rows(&note).into_iter().map(|r| r.text).collect();
        assert_eq!(texts, ["hello", "item", "", "Todo", "buy", ""]);
    }

    #[test]
    fn numbering_markers_follow_the_list_kind() {
        let mut note = note_with(&[NewBlock::Numbered]);
        add_item(&mut note, 1, "x".into());
        add_item(&mut note, 1, "y".into());
        let markers: Vec<_> = rows(&note)
            .into_iter()
            .filter(|r| r.kind == RowKind::ListItem)
            .map(|r| r.marker)
            .collect();
        assert_eq!(markers, ["1.", "2.", "3."]);
        assert_eq!(roman(14, true), "XIV");
        assert_eq!(letters(27, false), "a");
    }

    #[test]
    fn toggling_and_removing_items() {
        let mut note = note_with(&[NewBlock::Checklist]);
        toggle(&mut note, 1, 0);
        assert!(
            rows(&note)
                .iter()
                .any(|r| r.kind == RowKind::CheckItem && r.checked)
        );
        toggle(&mut note, 1, 0);
        assert!(!rows(&note).iter().any(|r| r.checked));
        remove_item(&mut note, 1, 0);
        assert_eq!(
            rows(&note)
                .iter()
                .filter(|r| r.kind == RowKind::CheckItem)
                .count(),
            0
        );
    }

    #[test]
    fn a_list_without_items_disappears() {
        let mut note = note_with(&[NewBlock::Bullets]);
        remove_item(&mut note, 1, 0);
        assert_eq!(note.blocks.len(), 1);
    }

    #[test]
    fn blocks_move_and_delete() {
        let mut note = note_with(&[NewBlock::Quote, NewBlock::Code]);
        assert_eq!(move_block(&mut note, 2, -1), Some(1));
        assert!(matches!(note.blocks[1], Block::Code(_)));
        assert_eq!(move_block(&mut note, 0, -1), None);
        assert_eq!(move_block(&mut note, 2, 1), None);
        delete_block(&mut note, 1);
        assert_eq!(note.blocks.len(), 2);
        delete_block(&mut note, 9);
        assert_eq!(note.blocks.len(), 2);
    }

    #[test]
    fn heading_levels_cycle() {
        let mut note = note_with(&[]);
        let kinds: Vec<_> = (0..4)
            .map(|_| {
                cycle_level(&mut note, 0);
                rows(&note)[0].kind
            })
            .collect();
        assert_eq!(
            kinds,
            [
                RowKind::Heading1,
                RowKind::Heading2,
                RowKind::Heading3,
                RowKind::Paragraph
            ]
        );
    }

    fn with_bold(text: &str, start: usize, end: usize) -> Note {
        let mut note = note_with(&[]);
        if let Block::Text(b) = &mut note.blocks[0] {
            b.text = text.into();
            b.spans = vec![TextSpan {
                start,
                end,
                kind: SpanType::Bold,
            }];
        }
        note
    }

    fn spans(note: &Note) -> Vec<(usize, usize)> {
        match &note.blocks[0] {
            Block::Text(b) => b.spans.iter().map(|s| (s.start, s.end)).collect(),
            _ => unreachable!(),
        }
    }

    #[test]
    fn formatting_follows_the_text_when_it_is_edited() {
        // "hello big world", "big" is bold (6..9).
        let mut note = with_bold("hello big world", 6, 9);
        set_text(&mut note, 0, 0, "oh hello big world");
        assert_eq!(spans(&note), [(9, 12)]);
        set_text(&mut note, 0, 0, "oh hello big");
        assert_eq!(spans(&note), [(9, 12)]);
        // Typing inside the bold part makes it longer.
        set_text(&mut note, 0, 0, "oh hello bXig");
        assert_eq!(spans(&note), [(9, 13)]);
        // Deleting all of it removes the span.
        set_text(&mut note, 0, 0, "oh hello ");
        assert_eq!(spans(&note), []);
    }

    #[test]
    fn formatting_counts_utf16_units() {
        // The emoji is two units, so "bold" is 3..7.
        let mut note = with_bold("😀 bold", 3, 7);
        set_text(&mut note, 0, 0, "😀😀 bold");
        assert_eq!(spans(&note), [(5, 9)]);
    }

    #[test]
    fn tags_are_cleaned_like_on_the_phone() {
        assert_eq!(
            parse_tags("Work, #Ideas , work,, big idea"),
            ["work", "ideas", "big-idea"]
        );
        assert!(parse_tags("").is_empty());
    }
}
