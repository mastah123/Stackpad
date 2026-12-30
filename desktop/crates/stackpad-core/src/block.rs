//! The block types a note is made of, in the phone's JSON spelling.
//!
//! Notes: spans are UTF-16 offsets (see [`crate::utf16`]); enum values are written in capitals
//! (`"BOLD"`); the block kind is the `type` field (`"text"`, `"list"` and so on).

use serde::{Deserialize, Serialize};

/// Heading level of a text block. Only read from older notes; headings are line spans now.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum TextLevel {
    #[default]
    Paragraph,
    H1,
    H2,
    H3,
}

/// Size of the whole text block.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum TextSize {
    Small,
    #[default]
    Normal,
    Large,
    Huge,
}

/// Inline formatting. H1 to H3 are line headings: a heading span covers one whole line.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum SpanType {
    #[serde(rename = "BOLD")]
    Bold,
    #[serde(rename = "ITALIC")]
    Italic,
    #[serde(rename = "UNDERLINE")]
    Underline,
    #[serde(rename = "H1")]
    H1,
    #[serde(rename = "H2")]
    H2,
    #[serde(rename = "H3")]
    H3,
    #[serde(rename = "FONT_SERIF")]
    FontSerif,
    #[serde(rename = "FONT_MONO")]
    FontMono,
    #[serde(rename = "FONT_HANDWRITING")]
    FontHandwriting,
    #[serde(rename = "HIGHLIGHT_1")]
    Highlight1,
    #[serde(rename = "HIGHLIGHT_2")]
    Highlight2,
    #[serde(rename = "HIGHLIGHT_3")]
    Highlight3,
    #[serde(rename = "HIGHLIGHT_4")]
    Highlight4,
    #[serde(rename = "HIGHLIGHT_5")]
    Highlight5,
    #[serde(rename = "HIGHLIGHT_6")]
    Highlight6,
    #[serde(rename = "LINE_TIGHT")]
    LineTight,
    #[serde(rename = "LINE_RELAXED")]
    LineRelaxed,
    #[serde(rename = "LINE_LOOSE")]
    LineLoose,
    #[serde(rename = "STRIKE")]
    Strike,
    #[serde(rename = "COLOR_1")]
    Color1,
    #[serde(rename = "COLOR_2")]
    Color2,
    #[serde(rename = "COLOR_3")]
    Color3,
    #[serde(rename = "COLOR_4")]
    Color4,
    #[serde(rename = "COLOR_5")]
    Color5,
    #[serde(rename = "COLOR_6")]
    Color6,
}

/// A formatted range `[start, end)` inside a text block, in UTF-16 code units.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct TextSpan {
    pub start: usize,
    pub end: usize,
    #[serde(rename = "type")]
    pub kind: SpanType,
}

/// Marker style of a list block.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ListKind {
    Bullet,
    Numbered,
    Lettered,
    BulletHollow,
    BulletSquare,
    UpperAlpha,
    UpperRoman,
    LowerRoman,
    Greek,
    Checkbox,
}

/// Why a link has no preview picture.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum PreviewIssue {
    NoPicture,
    Blocked,
    Failed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ListItem {
    pub id: String,
    #[serde(default)]
    pub text: String,
    #[serde(default)]
    pub checked: bool,
    /// Nesting level: 0 is the top level, up to 4.
    #[serde(default)]
    pub indent: u8,
    /// Formatting of the item's text (headings, bold, ...), like the spans of a text block.
    #[serde(default)]
    pub spans: Vec<TextSpan>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChecklistItem {
    pub id: String,
    #[serde(default)]
    pub text: String,
    #[serde(default)]
    pub checked: bool,
    /// Due date as an ISO local date (`2026-11-10`).
    #[serde(default)]
    pub due_date: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct TextBlock {
    pub id: String,
    #[serde(default)]
    pub level: TextLevel,
    #[serde(default)]
    pub text: String,
    #[serde(default)]
    pub spans: Vec<TextSpan>,
    #[serde(default)]
    pub size: TextSize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ListBlock {
    pub id: String,
    pub kind: ListKind,
    pub items: Vec<ListItem>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChecklistBlock {
    pub id: String,
    #[serde(default)]
    pub title: String,
    pub items: Vec<ChecklistItem>,
    #[serde(default)]
    pub auto_sort: bool,
    #[serde(default)]
    pub hide_completed: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ImageBlock {
    pub id: String,
    /// File name inside the media folder.
    pub file_name: String,
    /// No longer shown; kept so older notes and backups still load.
    #[serde(default)]
    pub caption: String,
    /// The picture before the first edit, or `None` when never edited.
    #[serde(default)]
    pub original_file_name: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SheetBlock {
    pub id: String,
    /// Row-major raw cell contents; text starting with `=` is a formula.
    pub cells: Vec<Vec<String>>,
    #[serde(default)]
    pub column_widths: Vec<i32>,
    #[serde(default)]
    pub row_heights: Vec<i32>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AudioBlock {
    pub id: String,
    pub file_name: String,
    pub duration_ms: i64,
    /// Waveform bar heights, 0 to 100.
    pub waveform: Vec<i32>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LinkBlock {
    pub id: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub url: String,
    /// Preview picture saved in the media folder.
    #[serde(default)]
    pub image: Option<String>,
    #[serde(default)]
    pub preview_checked: bool,
    #[serde(default)]
    pub preview_issue: Option<PreviewIssue>,
    /// The site's icon (media file) that stands in for a missing picture.
    #[serde(default)]
    pub icon: Option<String>,
    #[serde(default)]
    pub site_name: String,
    #[serde(default)]
    pub summary: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PromptBlock {
    pub id: String,
    #[serde(default)]
    pub text: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct QuoteBlock {
    pub id: String,
    #[serde(default)]
    pub text: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CodeBlock {
    pub id: String,
    #[serde(default)]
    pub text: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DividerBlock {
    pub id: String,
}

/// One building block of a note.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Block {
    Text(TextBlock),
    List(ListBlock),
    Checklist(ChecklistBlock),
    Image(ImageBlock),
    Sheet(SheetBlock),
    Audio(AudioBlock),
    Link(LinkBlock),
    Prompt(PromptBlock),
    Quote(QuoteBlock),
    Code(CodeBlock),
    Divider(DividerBlock),
}

impl Block {
    pub fn id(&self) -> &str {
        match self {
            Block::Text(b) => &b.id,
            Block::List(b) => &b.id,
            Block::Checklist(b) => &b.id,
            Block::Image(b) => &b.id,
            Block::Sheet(b) => &b.id,
            Block::Audio(b) => &b.id,
            Block::Link(b) => &b.id,
            Block::Prompt(b) => &b.id,
            Block::Quote(b) => &b.id,
            Block::Code(b) => &b.id,
            Block::Divider(b) => &b.id,
        }
    }

    /// Every media file this block keeps on disk; an edited picture also keeps its original.
    pub fn media_file_names(&self) -> Vec<String> {
        match self {
            Block::Image(b) => std::iter::once(b.file_name.clone())
                .chain(b.original_file_name.clone())
                .collect(),
            Block::Audio(b) => vec![b.file_name.clone()],
            Block::Link(b) => b.image.iter().chain(b.icon.iter()).cloned().collect(),
            _ => Vec::new(),
        }
    }
}
