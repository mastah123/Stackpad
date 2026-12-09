//! Where the app keeps its files, and the name this computer shows to phones.

use std::path::PathBuf;

/// The folder for the database, media, certificate and paired phones.
pub fn data_dir() -> PathBuf {
    data_dir_from(std::env::consts::OS, &|key| std::env::var(key).ok())
}

pub fn data_dir_from(os: &str, env: &dyn Fn(&str) -> Option<String>) -> PathBuf {
    let join = |base: Option<String>, rest: &[&str]| {
        base.map(|base| {
            let mut path = PathBuf::from(base);
            path.extend(rest);
            path
        })
    };
    match os {
        "windows" => join(env("APPDATA"), &["Stackpad"]),
        "macos" => join(env("HOME"), &["Library", "Application Support", "Stackpad"]),
        _ => join(env("XDG_DATA_HOME"), &["stackpad"])
            .or_else(|| join(env("HOME"), &[".local", "share", "stackpad"])),
    }
    .unwrap_or_else(|| PathBuf::from("stackpad-data"))
}

/// The computer's name, or a fixed one when the system does not tell.
pub fn device_name(env: &dyn Fn(&str) -> Option<String>) -> String {
    ["COMPUTERNAME", "HOSTNAME", "HOST"]
        .iter()
        .filter_map(|key| env(key))
        .map(|name| name.trim().to_string())
        .find(|name| !name.is_empty())
        .unwrap_or_else(|| "Stackpad PC".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    fn env<'a>(pairs: &'a [(&'a str, &'a str)]) -> impl Fn(&str) -> Option<String> + 'a {
        move |key| {
            pairs
                .iter()
                .find(|(k, _)| *k == key)
                .map(|(_, v)| v.to_string())
        }
    }

    #[test]
    fn each_system_has_its_usual_place() {
        let e = env(&[("APPDATA", "/a"), ("HOME", "/h")]);
        assert_eq!(data_dir_from("windows", &e), Path::new("/a/Stackpad"));
        assert_eq!(
            data_dir_from("macos", &e),
            Path::new("/h/Library/Application Support/Stackpad")
        );
        assert_eq!(
            data_dir_from("linux", &e),
            Path::new("/h/.local/share/stackpad")
        );
        let xdg = env(&[("XDG_DATA_HOME", "/x"), ("HOME", "/h")]);
        assert_eq!(data_dir_from("linux", &xdg), Path::new("/x/stackpad"));
    }

    #[test]
    fn without_any_variable_a_local_folder_is_used() {
        assert_eq!(
            data_dir_from("linux", &env(&[])),
            Path::new("stackpad-data")
        );
    }

    #[test]
    fn device_name_skips_empty_values() {
        assert_eq!(
            device_name(&env(&[("COMPUTERNAME", "  "), ("HOSTNAME", "desk")])),
            "desk"
        );
        assert_eq!(device_name(&env(&[])), "Stackpad PC");
    }
}
