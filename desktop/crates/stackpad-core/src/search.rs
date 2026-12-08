//! Word-based search over a note's title, content and tags. Same behavior as the phone.
//! Ranges are byte ranges into the text, so they can be used to slice it.

use std::ops::Range;

pub const MAX_WORDS: usize = 8;
pub const SNIPPET_LENGTH: usize = 120;
const ELLIPSIS: &str = "…";

/// The words of a query: split on spaces, de-duplicated ignoring case, capped. A blank query has none.
pub fn words(query: &str) -> Vec<String> {
    let mut result: Vec<String> = Vec::new();
    for word in query.split_whitespace() {
        let lower = word.to_lowercase();
        if !result.iter().any(|w| w.to_lowercase() == lower) {
            result.push(word.to_string());
        }
    }
    result.truncate(MAX_WORDS);
    result
}

/// Finds `word` in `text` at or after byte `from`, ignoring case. Returns the byte range found.
fn find_ignore_case(text: &str, word: &str, from: usize) -> Option<Range<usize>> {
    if word.is_empty() {
        return None;
    }
    for (start, _) in text.char_indices().filter(|(i, _)| *i >= from) {
        let mut rest = text[start..].char_indices();
        let mut end = start;
        let mut matched = true;
        for wanted in word.chars() {
            match rest.next() {
                Some((offset, got)) if got.to_lowercase().eq(wanted.to_lowercase()) => {
                    end = start + offset + got.len_utf8();
                }
                _ => {
                    matched = false;
                    break;
                }
            }
        }
        if matched {
            return Some(start..end);
        }
    }
    None
}

/// True when every word appears (ignoring case) in the title, the content or the tags.
pub fn matches(words: &[String], title: &str, content: &str, tags: &[String]) -> bool {
    let haystack = format!("{title}\n{content}\n{}", tags.join(" "));
    words
        .iter()
        .all(|word| find_ignore_case(&haystack, word, 0).is_some())
}

/// Where the words occur in `text`, as sorted, merged byte ranges (for highlighting).
pub fn ranges(text: &str, words: &[String]) -> Vec<Range<usize>> {
    let mut found: Vec<Range<usize>> = Vec::new();
    for word in words {
        let mut from = 0;
        while let Some(range) = find_ignore_case(text, word, from) {
            from = range.end;
            found.push(range);
        }
    }
    found.sort_by_key(|range| range.start);
    let mut merged: Vec<Range<usize>> = Vec::new();
    for range in found {
        match merged.last_mut() {
            Some(last) if range.start <= last.end => last.end = last.end.max(range.end),
            _ => merged.push(range),
        }
    }
    merged
}

/// Collapses every run of whitespace into one space and trims the ends.
pub fn flatten(text: &str) -> String {
    text.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// A short piece of `content` to show under a search hit: the start of the note when a word is
/// visible there, otherwise a window around the first match.
pub fn snippet(content: &str, words: &[String], max_length: usize) -> String {
    let flat = flatten(content);
    let chars: Vec<char> = flat.chars().collect();
    if chars.len() <= max_length {
        return flat;
    }
    let head = |n: usize| chars.iter().take(n).collect::<String>();
    let Some(first) = ranges(&flat, words)
        .first()
        .map(|r| flat[..r.start].chars().count())
    else {
        return head(max_length);
    };
    if first + 1 <= max_length.saturating_sub(10) {
        return head(max_length);
    }
    let start = first.saturating_sub(max_length / 4);
    let end = (start + max_length).min(chars.len());
    let body: String = chars[start..end].iter().collect();
    let prefix = if start > 0 { ELLIPSIS } else { "" };
    let suffix = if end < chars.len() { ELLIPSIS } else { "" };
    format!("{prefix}{}{suffix}", body.trim())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn w(items: &[&str]) -> Vec<String> {
        items.iter().map(|s| s.to_string()).collect()
    }

    #[test]
    fn words_are_split_deduplicated_and_capped() {
        assert_eq!(words("  a  B b  c "), ["a", "B", "c"]);
        assert!(words("   ").is_empty());
        let many = (0..20)
            .map(|i| format!("w{i}"))
            .collect::<Vec<_>>()
            .join(" ");
        assert_eq!(words(&many).len(), MAX_WORDS);
    }

    #[test]
    fn every_word_must_appear_ignoring_case() {
        assert!(matches(
            &w(&["milk", "EGG"]),
            "Shopping",
            "buy Milk and eggs",
            &[]
        ));
        assert!(!matches(
            &w(&["milk", "bread"]),
            "Shopping",
            "buy milk",
            &[]
        ));
        assert!(matches(&w(&["work"]), "", "", &w(&["work"])));
        assert!(matches(&[], "", "", &[]));
    }

    #[test]
    fn matching_handles_non_ascii() {
        assert!(matches(&w(&["café"]), "", "un CAFÉ noir", &[]));
        assert!(matches(&w(&["日本"]), "", "日本語", &[]));
    }

    #[test]
    fn ranges_are_sorted_and_merged() {
        let text = "ab abab";
        assert_eq!(ranges(text, &w(&["ab"])), [0..2, 3..7]);
        assert_eq!(ranges("hello", &w(&["hel", "llo"])), [0..5]);
        assert!(ranges("hello", &w(&["xyz"])).is_empty());
    }

    #[test]
    fn ranges_are_valid_byte_slices_after_multibyte_text() {
        let text = "é match";
        let found = ranges(text, &w(&["match"]));
        assert_eq!(&text[found[0].clone()], "match");
    }

    #[test]
    fn short_content_is_returned_flattened() {
        assert_eq!(snippet("a\n\n b", &w(&["a"]), 120), "a b");
    }

    #[test]
    fn snippet_shows_the_start_when_a_word_is_visible_there() {
        let text = format!("start word {}", "x".repeat(300));
        let shown = snippet(&text, &w(&["word"]), 50);
        assert!(shown.starts_with("start word"));
        assert_eq!(shown.chars().count(), 50);
    }

    #[test]
    fn snippet_windows_around_a_late_match() {
        let text = format!("{} needle {}", "a".repeat(200), "b".repeat(200));
        let shown = snippet(&text, &w(&["needle"]), 60);
        assert!(shown.contains("needle"));
        assert!(shown.starts_with('…') && shown.ends_with('…'));
    }

    #[test]
    fn snippet_without_a_match_is_the_start() {
        let text = "q".repeat(300);
        assert_eq!(snippet(&text, &w(&["zzz"]), 40), "q".repeat(40));
    }
}
