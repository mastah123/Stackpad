# Stackpad desktop

Rust code for the Stackpad desktop app and Wi-Fi sync. Work in progress, built in batches; see
[`docs/DESKTOP.md`](../docs/DESKTOP.md) for the design.

| Batch | Contents | Status |
| --- | --- | --- |
| 1 | `stackpad-core`: note and block model, the phone's backup JSON, UTF-16 text offsets, golden test file | Written, to be verified by CI |
| 2 | Local storage (SQLite), search text, version history | Not started |
| 3 | Sync protocol and the Android side | Not started |
| 4 | Slint app shell: list, folders, tags, search, trash, QR screen | Not started |
| 5+ | Editor and block types, import and export, packaging | Not started |

## Build and test

```
cd desktop
cargo test --workspace
```

Needs Rust 1.85 or newer (edition 2024).

## Compatibility with the phone

`crates/stackpad-core/tests/fixtures/backup.json` is a backup in the phone's exact JSON spelling.
`cargo test` reads it, writes it back and compares the result, so the two apps keep understanding each
other. When the phone's format changes, update this file in the same commit.
