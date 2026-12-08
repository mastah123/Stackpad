//! Handling two devices whose clocks disagree.

/// A phone and a PC further apart than this are refused: times could not be compared fairly.
pub const MAX_SKEW_MS: i64 = 5 * 60 * 1000;

/// How far the peer's clock is ahead of ours (negative when behind).
///
/// `sent_at` and `received_at` are our own times around one request; `peer_time` is the peer's
/// clock when it answered. The answer is assumed to have been made halfway through.
pub fn offset(sent_at: i64, peer_time: i64, received_at: i64) -> i64 {
    peer_time - (sent_at + (received_at - sent_at) / 2)
}

pub fn is_acceptable(offset_ms: i64) -> bool {
    offset_ms.abs() <= MAX_SKEW_MS
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn same_clock_has_no_offset() {
        assert_eq!(offset(1000, 1050, 1100), 0);
    }

    #[test]
    fn peer_ahead_is_positive() {
        assert_eq!(offset(1000, 61_050, 1100), 60_000);
    }

    #[test]
    fn peer_behind_is_negative() {
        assert_eq!(offset(1000, -58_950, 1100), -60_000);
    }

    #[test]
    fn limit_is_inclusive() {
        assert!(is_acceptable(MAX_SKEW_MS));
        assert!(is_acceptable(-MAX_SKEW_MS));
        assert!(!is_acceptable(MAX_SKEW_MS + 1));
    }
}
