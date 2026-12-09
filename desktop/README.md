# Stackpad desktop

Rust code for the Stackpad desktop app and Wi-Fi sync. Work in progress, built in batches; see
[`docs/DESKTOP.md`](../docs/DESKTOP.md) for the design.

| Batch | Contents | Status |
| --- | --- | --- |
| 1 | `stackpad-core`: note and block model (all 11 block types), the phone's backup JSON, UTF-16 text offsets, golden test file | Written, to be verified by CI |
| 2 | `stackpad-store`: SQLite storage, search, tags, folders, trash, version history, backup merge; the phone's tag, search, trash and history rules in `stackpad-core` | Written, to be verified by CI |
| 3a | `stackpad-sync`: merge rules, clock check, messages; deletions and folder times in the store (database version 2) | Written, to be verified by CI |
| 3b | Android: database migration 5 to 6 for deletions, folder times and device identity | Written, to be verified by CI |
| 3c-1 | `stackpad-link`: certificates, pairing code, TLS with pinned fingerprints, the sync session, tested over loopback TLS | Written, to be verified by CI |
| 3c-2 | Phone side: QR scan, certificate, client, Settings screen (Android) | Written, to be verified by CI |
| 3c-3 | PC listener, pairing QR picture, address detection | Written, to be verified by CI |
| 4a | `stackpad-app`: the Slint window: notes list, tabs, search, reading view, sync panel with pairing QR and paired phones (no editing yet) | Written, to be verified by CI |
| 4b | Editing on the PC: new note, title, text, lists, checklists, quotes, code, dividers, move/delete blocks, pin, archive, trash, restore, delete forever, tags, folders (create, assign, filter), automatic saving | Written, to be verified by CI |
| 3c-4 | Network discovery (mDNS) on both sides | Not started |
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
