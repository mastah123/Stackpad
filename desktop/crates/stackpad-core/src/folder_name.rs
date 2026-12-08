//! Folder names: trimmed, inner spaces collapsed, at most 40 characters.

pub const MAX_LENGTH: usize = 40;

/// Trims and collapses spaces; `None` when no usable name is left.
pub fn normalize(raw: &str) -> Option<String> {
    let collapsed = raw.split_whitespace().collect::<Vec<_>>().join(" ");
    let cut: String = collapsed.chars().take(MAX_LENGTH).collect();
    let name = cut.trim();
    (!name.is_empty()).then(|| name.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn collapses_and_trims() {
        assert_eq!(normalize("  My   Folder "), Some("My Folder".into()));
        assert_eq!(normalize("   "), None);
    }

    #[test]
    fn long_names_are_cut_and_retrimmed() {
        let name = format!("{} {}", "a".repeat(39), "b");
        assert_eq!(normalize(&name).unwrap(), "a".repeat(39));
        assert_eq!(
            normalize(&"x".repeat(60)).unwrap().chars().count(),
            MAX_LENGTH
        );
    }
}
