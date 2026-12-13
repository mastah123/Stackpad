//! The few options the PC app remembers: light or dark look, and the name shown to phones.
//! Stored as plain `key=value` lines in `settings.txt` inside the data folder.

use std::fs;
use std::io;
use std::path::Path;

const MAX_NAME_CHARS: usize = 60;

#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct Settings {
    pub dark: bool,
    /// Name shown on the phone. `None` means use the computer's own name.
    pub device_name: Option<String>,
}

/// Trims a typed name to one line of at most 60 characters. Empty means "use the computer's name".
pub fn clean_name(raw: &str) -> Option<String> {
    let one_line: String = raw.split_whitespace().collect::<Vec<_>>().join(" ");
    let short: String = one_line.chars().take(MAX_NAME_CHARS).collect();
    if short.is_empty() { None } else { Some(short) }
}

impl Settings {
    pub fn parse(text: &str) -> Settings {
        let mut settings = Settings::default();
        for line in text.lines() {
            let Some((key, value)) = line.split_once('=') else {
                continue;
            };
            match key.trim() {
                "theme" => settings.dark = value.trim() == "dark",
                "device_name" => settings.device_name = clean_name(value),
                _ => {}
            }
        }
        settings
    }

    pub fn render(&self) -> String {
        let theme = if self.dark { "dark" } else { "light" };
        let name = self.device_name.as_deref().unwrap_or("");
        format!("theme={theme}\ndevice_name={name}\n")
    }

    pub fn load(path: &Path) -> Settings {
        fs::read_to_string(path)
            .map(|text| Settings::parse(&text))
            .unwrap_or_default()
    }

    pub fn save(&self, path: &Path) -> io::Result<()> {
        fs::write(path, self.render())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn round_trips() {
        let s = Settings {
            dark: true,
            device_name: Some("Office PC".into()),
        };
        assert_eq!(Settings::parse(&s.render()), s);
        let plain = Settings::default();
        assert_eq!(Settings::parse(&plain.render()), plain);
    }

    #[test]
    fn bad_input_gives_defaults() {
        assert_eq!(
            Settings::parse("garbage\n=\ntheme=blue"),
            Settings::default()
        );
    }

    #[test]
    fn names_are_one_short_line() {
        assert_eq!(clean_name("  My \n PC  "), Some("My PC".into()));
        assert_eq!(clean_name("   "), None);
        assert_eq!(clean_name(&"x".repeat(100)).unwrap().chars().count(), 60);
    }
}
