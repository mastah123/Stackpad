//! Tag rules: lowercase, no spaces or commas, short, and unique per note. Same rules as the phone.

pub const MAX_LENGTH: usize = 24;
pub const MAX_PER_NOTE: usize = 10;

/// Tags are stored as one text separated by new lines.
const SEPARATOR: char = '\n';

/// A tag and how many notes use it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TagCount {
    pub tag: String,
    pub count: usize,
}

/// Cleans user input into a tag, or `None` when nothing usable is left.
pub fn normalize(raw: &str) -> Option<String> {
    let lowered = raw
        .trim()
        .trim_start_matches('#')
        .to_lowercase()
        .replace(',', " ");
    let dashed = lowered.split_whitespace().collect::<Vec<_>>().join("-");
    // The phone cuts after 24 UTF-16 units; characters are the same for everything but emoji.
    let cut: String = dashed.chars().take(MAX_LENGTH).collect();
    let cleaned = cut.trim_matches('-');
    (!cleaned.is_empty()).then(|| cleaned.to_string())
}

/// Adds `raw` to `tags`. Invalid, duplicate or over-limit input leaves the list unchanged.
pub fn add(tags: &[String], raw: &str) -> Vec<String> {
    let mut result = tags.to_vec();
    if let Some(tag) = normalize(raw) {
        if !result.contains(&tag) && result.len() < MAX_PER_NOTE {
            result.push(tag);
        }
    }
    result
}

pub fn serialize(tags: &[String]) -> String {
    tags.join(&SEPARATOR.to_string())
}

pub fn parse(stored: &str) -> Vec<String> {
    stored
        .split(SEPARATOR)
        .filter(|tag| !tag.is_empty())
        .map(str::to_string)
        .collect()
}

/// Tags across many notes with usage counts: most used first, then alphabetical.
pub fn count(per_note: &[Vec<String>]) -> Vec<TagCount> {
    let mut counts: Vec<TagCount> = Vec::new();
    for tag in per_note.iter().flatten() {
        match counts.iter_mut().find(|entry| &entry.tag == tag) {
            Some(entry) => entry.count += 1,
            None => counts.push(TagCount {
                tag: tag.clone(),
                count: 1,
            }),
        }
    }
    counts.sort_by(|a, b| b.count.cmp(&a.count).then_with(|| a.tag.cmp(&b.tag)));
    counts
}

#[cfg(test)]
mod tests {
    use super::*;

    fn list(items: &[&str]) -> Vec<String> {
        items.iter().map(|s| s.to_string()).collect()
    }

    #[test]
    fn normalizes_like_the_phone() {
        assert_eq!(
            normalize("  #Hello World, Again "),
            Some("hello-world-again".into())
        );
        assert_eq!(normalize("##"), None);
        assert_eq!(normalize("   "), None);
        assert_eq!(normalize("-a-"), Some("a".into()));
    }

    #[test]
    fn long_tags_are_cut() {
        let tag = normalize(&"a".repeat(40)).unwrap();
        assert_eq!(tag.chars().count(), MAX_LENGTH);
    }

    #[test]
    fn add_ignores_duplicates_and_limits() {
        let tags = add(&list(&["work"]), "Work");
        assert_eq!(tags, list(&["work"]));
        let full: Vec<String> = (0..MAX_PER_NOTE).map(|i| format!("t{i}")).collect();
        assert_eq!(add(&full, "extra"), full);
        assert_eq!(add(&list(&["a"]), "b"), list(&["a", "b"]));
    }

    #[test]
    fn serialize_and_parse_round_trip() {
        let tags = list(&["a", "b-c"]);
        assert_eq!(serialize(&tags), "a\nb-c");
        assert_eq!(parse("a\nb-c"), tags);
        assert!(parse("").is_empty());
    }

    #[test]
    fn counts_most_used_first_then_alphabetical() {
        let counted = count(&[list(&["b", "a"]), list(&["b"]), list(&["c"])]);
        let tags: Vec<&str> = counted.iter().map(|t| t.tag.as_str()).collect();
        assert_eq!(tags, ["b", "a", "c"]);
        assert_eq!(counted[0].count, 2);
    }
}
