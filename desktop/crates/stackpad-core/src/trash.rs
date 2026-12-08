//! How long deleted notes stay in the trash before they are erased for good.

pub const RETENTION_DAYS: i64 = 30;
const DAY_MS: i64 = 24 * 60 * 60 * 1000;

/// Notes trashed at or before this moment are expired.
pub fn cutoff(now: i64) -> i64 {
    now - RETENTION_DAYS * DAY_MS
}

/// Whole days left before the note is erased (rounded up, never negative).
pub fn days_left(trashed_at: i64, now: i64) -> i64 {
    let remaining = trashed_at + RETENTION_DAYS * DAY_MS - now;
    if remaining <= 0 {
        0
    } else {
        (remaining + DAY_MS - 1) / DAY_MS
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cutoff_is_thirty_days_back() {
        assert_eq!(cutoff(40 * DAY_MS), 10 * DAY_MS);
    }

    #[test]
    fn days_left_rounds_up_and_stops_at_zero() {
        assert_eq!(days_left(0, 0), 30);
        assert_eq!(days_left(0, 1), 30);
        assert_eq!(days_left(0, 29 * DAY_MS + 1), 1);
        assert_eq!(days_left(0, 30 * DAY_MS), 0);
        assert_eq!(days_left(0, 99 * DAY_MS), 0);
    }
}
