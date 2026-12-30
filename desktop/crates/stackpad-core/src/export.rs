//! Markdown and plain-text renderings of a note, used by Copy and Export on the PC.
//!
//! Headings (line spans) are kept; bold, italic and other inline styling is not written.

use crate::block::{Block, ChecklistBlock, ListBlock, ListKind, SheetBlock, SpanType, TextBlock};
use crate::note::Note;
use crate::utf16;

pub fn markdown(note: &Note) -> String {
    render(note, true)
}

pub fn plain_text(note: &Note) -> String {
    render(note, false)
}

fn render(note: &Note, md: bool) -> String {
    let mut parts: Vec<String> = Vec::new();
    let title = note.title.trim();
    if !title.is_empty() {
        parts.push(if md {
            format!("# {title}")
        } else {
            title.to_string()
        });
    }
    for block in &note.blocks {
        if let Some(part) = block_text(block, md) {
            parts.push(part);
        }
    }
    let mut out = parts.join("\n\n");
    out.push('\n');
    out
}

fn block_text(block: &Block, md: bool) -> Option<String> {
    let text = match block {
        Block::Text(b) => text_lines(b, md),
        Block::List(b) => list_lines(b, md),
        Block::Checklist(b) => checklist_lines(b, md),
        Block::Image(b) => {
            if md {
                format!("![picture]({})", b.file_name)
            } else {
                "[Picture]".to_string()
            }
        }
        Block::Sheet(b) => sheet_lines(b, md),
        Block::Audio(_) => "[Recording]".to_string(),
        Block::Link(b) => {
            let name = if b.title.trim().is_empty() {
                &b.url
            } else {
                &b.title
            };
            match (md, b.url.is_empty()) {
                (true, false) => format!("[{name}]({})", b.url),
                (false, false) if name != &b.url => format!("{name} {}", b.url),
                _ => name.to_string(),
            }
        }
        Block::Prompt(b) => quote(&b.text, md),
        Block::Quote(b) => quote(&b.text, md),
        Block::Code(b) => {
            if md {
                format!("```\n{}\n```", b.text)
            } else {
                b.text.clone()
            }
        }
        Block::Divider(_) => "---".to_string(),
    };
    if text.trim().is_empty() {
        None
    } else {
        Some(text)
    }
}

fn quote(text: &str, md: bool) -> String {
    if !md {
        return text.to_string();
    }
    text.lines()
        .map(|line| format!("> {line}"))
        .collect::<Vec<_>>()
        .join("\n")
}

fn text_lines(block: &TextBlock, md: bool) -> String {
    if !md {
        return block.text.clone();
    }
    let mut start = 0usize;
    let mut lines = Vec::new();
    for line in block.text.split('\n') {
        let level = block
            .spans
            .iter()
            .filter(|s| s.start <= start && start < s.end.max(s.start + 1))
            .find_map(|s| match s.kind {
                SpanType::H1 => Some(1),
                SpanType::H2 => Some(2),
                SpanType::H3 => Some(3),
                _ => None,
            });
        match level {
            Some(n) if !line.trim().is_empty() => {
                lines.push(format!("{} {line}", "#".repeat(n + 1)));
            }
            _ => lines.push(line.to_string()),
        }
        start += utf16::len(line) + 1;
    }
    lines.join("\n")
}

fn letter(number: usize) -> char {
    (b'a' + ((number.max(1) - 1) % 26) as u8) as char
}

fn list_lines(block: &ListBlock, md: bool) -> String {
    let mut counters: Vec<usize> = Vec::new();
    let mut lines = Vec::new();
    for item in &block.items {
        let level = item.indent as usize;
        counters.resize(level + 1, 0);
        counters[level] += 1;
        let number = counters[level];
        let marker = match block.kind {
            ListKind::Numbered | ListKind::UpperRoman | ListKind::LowerRoman => {
                format!("{number}.")
            }
            ListKind::Lettered | ListKind::UpperAlpha | ListKind::Greek => {
                format!("{}.", letter(number))
            }
            ListKind::Checkbox => format!(
                "{} [{}]",
                if md { "-" } else { "" },
                if item.checked { "x" } else { " " }
            )
            .trim()
            .to_string(),
            _ => (if md { "-" } else { "•" }).to_string(),
        };
        lines.push(format!("{}{marker} {}", "  ".repeat(level), item.text));
    }
    lines.join("\n")
}

fn checklist_lines(block: &ChecklistBlock, md: bool) -> String {
    let mut lines = Vec::new();
    if !block.title.trim().is_empty() {
        lines.push(if md {
            format!("**{}**", block.title.trim())
        } else {
            block.title.trim().to_string()
        });
    }
    for item in &block.items {
        let mark = if item.checked { "x" } else { " " };
        lines.push(if md {
            format!("- [{mark}] {}", item.text)
        } else {
            format!("[{mark}] {}", item.text)
        });
    }
    lines.join("\n")
}

fn sheet_lines(block: &SheetBlock, md: bool) -> String {
    if !md {
        return block
            .cells
            .iter()
            .map(|row| row.join("\t"))
            .collect::<Vec<_>>()
            .join("\n");
    }
    let width = block.cells.iter().map(Vec::len).max().unwrap_or(0);
    if width == 0 {
        return String::new();
    }
    let line = |row: &Vec<String>| {
        let cells: Vec<String> = (0..width)
            .map(|i| {
                row.get(i)
                    .map_or(String::new(), |c| c.replace('|', "\\|").replace('\n', " "))
            })
            .collect();
        format!("| {} |", cells.join(" | "))
    };
    let mut lines = Vec::new();
    for (index, row) in block.cells.iter().enumerate() {
        lines.push(line(row));
        if index == 0 {
            lines.push(format!("|{}", " --- |".repeat(width)));
        }
    }
    lines.join("\n")
}

/// A one-line summary of the blocks (the first block with text), for lists such as the history.
pub fn blocks_preview(blocks: &[Block]) -> String {
    let text = blocks
        .iter()
        .find_map(|block| block_text(block, false))
        .unwrap_or_default();
    let one_line = text.split_whitespace().collect::<Vec<_>>().join(" ");
    one_line.chars().take(90).collect()
}

/// A file name for an export: the title with characters Windows does not allow removed.
pub fn file_stem(note: &Note) -> String {
    let cleaned: String = note
        .title
        .chars()
        .map(|c| {
            if "\\/:*?\"<>|".contains(c) || c.is_control() {
                ' '
            } else {
                c
            }
        })
        .collect();
    let joined = cleaned.split_whitespace().collect::<Vec<_>>().join(" ");
    let short: String = joined.chars().take(60).collect();
    let short = short.trim_matches('.').trim().to_string();
    if short.is_empty() {
        "Untitled".to_string()
    } else {
        short
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::block::{ChecklistItem, ListItem, QuoteBlock, TextLevel, TextSize, TextSpan};

    fn note(blocks: Vec<Block>) -> Note {
        Note {
            id: "n".into(),
            title: "My: note".into(),
            blocks,
            pinned: false,
            created_at: 0,
            updated_at: 0,
            folder_id: None,
            tags: vec![],
            color: 0,
            trashed_at: None,
            locked: false,
            archived: false,
        }
    }

    fn item(text: &str, indent: u8, checked: bool) -> ListItem {
        ListItem {
            id: "i".into(),
            text: text.into(),
            checked,
            indent,
            spans: Vec::new(),
        }
    }

    #[test]
    fn markdown_has_title_headings_lists_and_quotes() {
        let text = Block::Text(TextBlock {
            id: "t".into(),
            level: TextLevel::Paragraph,
            text: "Big\nsmall".into(),
            spans: vec![TextSpan {
                start: 0,
                end: 3,
                kind: SpanType::H1,
            }],
            size: TextSize::Normal,
        });
        let list = Block::List(ListBlock {
            id: "l".into(),
            kind: ListKind::Numbered,
            items: vec![
                item("a", 0, false),
                item("b", 1, false),
                item("c", 0, false),
            ],
        });
        let quote = Block::Quote(QuoteBlock {
            id: "q".into(),
            text: "wise".into(),
        });
        let md = markdown(&note(vec![text, list, quote]));
        assert_eq!(
            md,
            "# My: note\n\n## Big\nsmall\n\n1. a\n  1. b\n2. c\n\n> wise\n"
        );
    }

    #[test]
    fn checklists_and_checkbox_lists_show_ticks() {
        let check = Block::Checklist(ChecklistBlock {
            id: "c".into(),
            title: "Todo".into(),
            items: vec![ChecklistItem {
                id: "1".into(),
                text: "x".into(),
                checked: true,
                due_date: None,
            }],
            auto_sort: false,
            hide_completed: false,
        });
        assert_eq!(plain_text(&note(vec![check])), "My: note\n\nTodo\n[x] x\n");
    }

    #[test]
    fn sheets_become_tables() {
        let sheet = Block::Sheet(SheetBlock {
            id: "s".into(),
            cells: vec![vec!["a".into(), "b".into()], vec!["1".into(), "2".into()]],
            column_widths: vec![],
            row_heights: vec![],
        });
        assert_eq!(
            markdown(&note(vec![sheet])),
            "# My: note\n\n| a | b |\n| --- | --- |\n| 1 | 2 |\n"
        );
    }

    #[test]
    fn file_names_are_safe() {
        assert_eq!(file_stem(&note(vec![])), "My note");
        let mut n = note(vec![]);
        n.title = "  ".into();
        assert_eq!(file_stem(&n), "Untitled");
    }
}
