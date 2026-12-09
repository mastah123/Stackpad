//! A note as plain lines for the reading view (no editing yet).

use stackpad_core::Note;
use stackpad_core::block::{Block, ListKind, TextLevel};

use crate::format;

/// How a line is drawn. The numbers are what `ui/app.slint` switches on.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Kind {
    Paragraph = 0,
    Heading1 = 1,
    Heading2 = 2,
    Heading3 = 3,
    Code = 4,
    Quote = 5,
    Divider = 6,
    /// Something this version cannot show yet (a picture, a recording).
    Muted = 7,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Line {
    pub kind: Kind,
    pub text: String,
    /// List nesting, 0 to 4.
    pub indent: u8,
}

fn line(kind: Kind, text: impl Into<String>) -> Line {
    Line {
        kind,
        text: text.into(),
        indent: 0,
    }
}

fn letters(number: u32, upper: bool) -> String {
    let base = if upper { b'A' } else { b'a' };
    let letter = base + ((number - 1) % 26) as u8;
    (letter as char).to_string()
}

fn marker(kind: ListKind, number: u32) -> String {
    match kind {
        ListKind::Bullet => "• ".into(),
        ListKind::BulletHollow => "◦ ".into(),
        ListKind::BulletSquare => "▪ ".into(),
        ListKind::Numbered => format!("{number}. "),
        ListKind::Lettered => format!("{}. ", letters(number, false)),
        ListKind::UpperAlpha => format!("{}. ", letters(number, true)),
        #[allow(unreachable_patterns)]
        _ => "• ".into(),
    }
}

/// The lines of a note. A locked note shows only a notice.
pub fn lines(note: &Note) -> Vec<Line> {
    if note.locked {
        return vec![line(
            Kind::Muted,
            "This note is locked on your phone. Opening locked notes on the computer is not available yet.",
        )];
    }
    let mut out = Vec::new();
    for block in &note.blocks {
        match block {
            Block::Text(text) => out.push(line(
                match text.level {
                    TextLevel::Paragraph => Kind::Paragraph,
                    TextLevel::H1 => Kind::Heading1,
                    TextLevel::H2 => Kind::Heading2,
                    TextLevel::H3 => Kind::Heading3,
                },
                text.text.clone(),
            )),
            Block::List(list) => {
                let mut counters = [0u32; 5];
                for item in &list.items {
                    let level = usize::from(item.indent.min(4));
                    counters[level] += 1;
                    counters[level + 1..].fill(0);
                    out.push(Line {
                        kind: Kind::Paragraph,
                        text: format!("{}{}", marker(list.kind, counters[level]), item.text),
                        indent: level as u8,
                    });
                }
            }
            Block::Checklist(list) => {
                if !list.title.is_empty() {
                    out.push(line(Kind::Heading3, list.title.clone()));
                }
                for item in &list.items {
                    if item.checked && list.hide_completed {
                        continue;
                    }
                    let mut text =
                        format!("{} {}", if item.checked { "☑" } else { "☐" }, item.text);
                    if let Some(due) = &item.due_date {
                        text.push_str(&format!("  (due {due})"));
                    }
                    out.push(line(Kind::Paragraph, text));
                }
            }
            Block::Image(_) => out.push(line(Kind::Muted, "[Picture]")),
            Block::Sheet(sheet) => {
                for row in &sheet.cells {
                    out.push(line(Kind::Code, row.join("  |  ")));
                }
            }
            Block::Audio(audio) => out.push(line(
                Kind::Muted,
                format!("[Recording {}]", format::duration(audio.duration_ms)),
            )),
            Block::Link(link) => {
                let title = if link.title.is_empty() {
                    &link.url
                } else {
                    &link.title
                };
                out.push(line(Kind::Paragraph, format!("{title}\n{}", link.url)));
            }
            Block::Prompt(prompt) => out.push(line(Kind::Quote, prompt.text.clone())),
            Block::Quote(quote) => out.push(line(Kind::Quote, quote.text.clone())),
            Block::Code(code) => out.push(line(Kind::Code, code.text.clone())),
            Block::Divider(_) => out.push(line(Kind::Divider, "")),
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use stackpad_core::block::{
        ChecklistBlock, ChecklistItem, ListBlock, ListItem, TextBlock, TextSize,
    };

    fn note(blocks: Vec<Block>) -> Note {
        Note {
            id: "n".into(),
            title: "T".into(),
            blocks,
            pinned: false,
            created_at: 0,
            updated_at: 0,
            folder_id: None,
            tags: Vec::new(),
            color: 0,
            trashed_at: None,
            locked: false,
            archived: false,
        }
    }

    fn item(text: &str, indent: u8) -> ListItem {
        ListItem {
            id: text.into(),
            text: text.into(),
            checked: false,
            indent,
        }
    }

    #[test]
    fn headings_and_paragraphs() {
        let blocks = vec![
            Block::Text(TextBlock {
                id: "a".into(),
                level: TextLevel::H2,
                text: "Title".into(),
                spans: Vec::new(),
                size: TextSize::Normal,
            }),
            Block::Text(TextBlock {
                id: "b".into(),
                level: TextLevel::Paragraph,
                text: "body".into(),
                spans: Vec::new(),
                size: TextSize::Normal,
            }),
        ];
        let result = lines(&note(blocks));
        assert_eq!(result[0].kind, Kind::Heading2);
        assert_eq!(result[1].text, "body");
    }

    #[test]
    fn numbered_lists_count_per_level() {
        let list = Block::List(ListBlock {
            id: "l".into(),
            kind: ListKind::Numbered,
            items: vec![
                item("a", 0),
                item("b", 0),
                item("c", 1),
                item("d", 1),
                item("e", 0),
                item("f", 1),
            ],
        });
        let texts: Vec<_> = lines(&note(vec![list]))
            .into_iter()
            .map(|l| l.text)
            .collect();
        assert_eq!(texts, ["1. a", "2. b", "1. c", "2. d", "3. e", "1. f"]);
    }

    #[test]
    fn checklists_show_state_and_can_hide_completed() {
        let make = |hide| {
            Block::Checklist(ChecklistBlock {
                id: "c".into(),
                title: "Todo".into(),
                items: vec![
                    ChecklistItem {
                        id: "1".into(),
                        text: "done".into(),
                        checked: true,
                        due_date: None,
                    },
                    ChecklistItem {
                        id: "2".into(),
                        text: "open".into(),
                        checked: false,
                        due_date: Some("2026-11-10".into()),
                    },
                ],
                auto_sort: false,
                hide_completed: hide,
            })
        };
        let shown: Vec<_> = lines(&note(vec![make(false)]))
            .into_iter()
            .map(|l| l.text)
            .collect();
        assert_eq!(shown, ["Todo", "☑ done", "☐ open  (due 2026-11-10)"]);
        let hidden: Vec<_> = lines(&note(vec![make(true)]))
            .into_iter()
            .map(|l| l.text)
            .collect();
        assert_eq!(hidden, ["Todo", "☐ open  (due 2026-11-10)"]);
    }

    #[test]
    fn locked_notes_show_only_a_notice() {
        let mut locked = note(vec![Block::Divider(stackpad_core::block::DividerBlock {
            id: "d".into(),
        })]);
        locked.locked = true;
        let result = lines(&locked);
        assert_eq!(result.len(), 1);
        assert_eq!(result[0].kind, Kind::Muted);
    }
}
