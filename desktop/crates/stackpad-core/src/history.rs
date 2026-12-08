//! When an earlier version of a note is kept, and how many are kept. Same policy as the phone.

/// At most one automatic version per this many milliseconds of editing.
pub const INTERVAL_MS: i64 = 10 * 60 * 1000;

pub const MAX_VERSIONS: usize = 20;

/// True when the note's previous state should be kept as a version because it is about to be
/// overwritten: the content changed, it was not empty, and the newest version is old enough (or
/// there is none yet).
pub fn should_capture(
    latest_captured_at: Option<i64>,
    now: i64,
    content_changed: bool,
    previous_is_blank: bool,
) -> bool {
    content_changed
        && !previous_is_blank
        && latest_captured_at.is_none_or(|latest| now - latest >= INTERVAL_MS)
}

/// Ids to delete so only the newest `max` remain; `ids_newest_first` must be sorted newest first.
pub fn ids_to_trim(ids_newest_first: &[i64], max: usize) -> Vec<i64> {
    ids_newest_first.iter().skip(max).copied().collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn first_change_is_kept() {
        assert!(should_capture(None, 0, true, false));
    }

    #[test]
    fn unchanged_or_blank_is_not_kept() {
        assert!(!should_capture(None, 0, false, false));
        assert!(!should_capture(None, 0, true, true));
    }

    #[test]
    fn spacing_between_versions() {
        assert!(!should_capture(Some(0), INTERVAL_MS - 1, true, false));
        assert!(should_capture(Some(0), INTERVAL_MS, true, false));
    }

    #[test]
    fn only_the_newest_are_kept() {
        let ids: Vec<i64> = (1..=25).rev().collect();
        let trim = ids_to_trim(&ids, MAX_VERSIONS);
        assert_eq!(trim, [5, 4, 3, 2, 1]);
        assert!(ids_to_trim(&[3, 2, 1], MAX_VERSIONS).is_empty());
    }
}
