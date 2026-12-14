//! Showing times. The date is in UTC: the app does not know the time zone yet.

/// `2026-12-09` for a time in milliseconds since 1970.
pub fn date(millis: i64) -> String {
    let days = millis.div_euclid(86_400_000);
    // Days to calendar date (Howard Hinnant's algorithm).
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let day_of_era = z.rem_euclid(146_097);
    let year_of_era =
        (day_of_era - day_of_era / 1460 + day_of_era / 36_524 - day_of_era / 146_096) / 365;
    let day_of_year = day_of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    let mp = (5 * day_of_year + 2) / 153;
    let day = day_of_year - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = year_of_era + era * 400 + i64::from(month <= 2);
    format!("{year:04}-{month:02}-{day:02}")
}

/// `2026-12-09 14:05` (UTC) for a time in milliseconds since 1970.
pub fn date_time(millis: i64) -> String {
    let minutes = millis.rem_euclid(86_400_000) / 60_000;
    format!("{} {:02}:{:02}", date(millis), minutes / 60, minutes % 60)
}

/// `1:05` for a length in milliseconds.
pub fn duration(millis: i64) -> String {
    let seconds = millis.max(0) / 1000;
    format!("{}:{:02}", seconds / 60, seconds % 60)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn known_dates() {
        assert_eq!(date(0), "1970-01-01");
        assert_eq!(date(1_796_000_000_000), "2026-11-30");
        assert_eq!(date(951_782_400_000), "2000-02-29");
        assert_eq!(date(-86_400_000), "1969-12-31");
    }

    #[test]
    fn dates_with_time() {
        assert_eq!(date_time(0), "1970-01-01 00:00");
        assert_eq!(
            date_time(951_782_400_000 + 14 * 3_600_000 + 5 * 60_000),
            "2000-02-29 14:05"
        );
    }

    #[test]
    fn durations() {
        assert_eq!(duration(65_000), "1:05");
        assert_eq!(duration(-5), "0:00");
    }
}
