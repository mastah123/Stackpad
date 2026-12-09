# Desktop app and Wi-Fi sync: design proposal

Status: proposal for review. Nothing here is built. It records the decisions you made and lists what is still open.

## Goal

A desktop version of Stackpad (Windows, macOS, Linux) written in Rust, with the same functions and look as the phone app,
and a way to sync notes between the computer and the phone over Wi-Fi without an account or a server.

Not goals: cloud sync, accounts, a relay server, syncing when the two devices are on different networks.

## Decisions so far

| Topic | Decision |
| --- | --- |
| Language and UI | Rust with Slint (a pure Rust UI, no web view) |
| Conflicts | Newest edit wins; the losing copy is kept in the note's version history |
| Sync scope | Notes, folders and tags; pictures, audio and files; trash state and settings |
| Repository | One repository: the desktop app lives in a `desktop/` folder next to the Android app |
| Pairing | Scan a QR once; the pairing is remembered and later syncs only need both apps open on the same Wi-Fi |

## Flow

1. Settings has a **Sync between PC and mobile** button on both apps. Both apps must be open.
2. On the computer the button shows a QR code. On the phone the button opens the camera to scan it.
3. After the scan the devices pair, then sync in both directions in the same session (computer to phone and phone to computer).
4. Next time, either side presses the same button: the devices find each other on the Wi-Fi and sync without a QR. The QR is needed again only after unpairing.
5. The result is shown on both: how many notes were added, updated, deleted and how many conflicts were kept as versions.

## Proposed architecture

A Cargo workspace in the `desktop/` folder of this repository, next to the Android app. The golden test files and the sync protocol notes are shared in the same repository, so a format change and its tests go in one commit. Desktop builds use their own GitHub Actions workflow and their own release assets, so the Android pipeline and its signing secrets stay untouched.

- `stackpad-core`: note model and block types, JSON codec compatible with the phone's format, SQLite storage (`rusqlite`), version history, search text, Markdown and plain-text export and import, formulas for tables, LaTeX and script conversion.
- `stackpad-sync`: pairing, discovery, the sync protocol and the merge rules. No UI; testable with two in-memory stores.
- `stackpad-desktop`: the Slint UI and OS integration (files, clipboard, window, tray).

The shared data format is the phone's existing `BackupFile` JSON (`formatVersion`, `folders`, `notes` with `blocks` using the `type` discriminator, `tags`, `color`, `pinned`, `trashedAt`, `archived`, `locked`). Sync sends notes in this shape, so the backup, the sync and the desktop store speak one format.

## Changes needed in the Android app

The current database cannot sync safely yet:

- **Deletions**: a note that is erased from the trash after 30 days leaves nothing behind, so a peer would bring it back. A tombstone table (`id`, `kind`, `deletedAt`) is needed for notes and folders. Moving to the trash is already a normal update (`trashedAt`).
- **Folders** have no `updatedAt`, so a rename cannot be compared. Add `updatedAt` to folders.
- **Device identity and sync state**: a stable random `deviceId`, the list of paired devices (name, certificate fingerprint, last sync time) and the last-synced state per peer.
- A Room migration from version 5 to 6 for the above, with a migration test.
- **Tags** are stored as text on each note, so they sync with their notes. Tag colors or standalone tags do not exist today.
- **Settings** to sync: theme and list preferences. Not synced: app lock, locked-note settings and the automatic backup folder, because they are tied to one device.

## Pairing and security

Proposal: mutual TLS with pinned certificates, no certificate authority.

- Each device creates a self-signed certificate once (`rcgen` + `rustls` on the computer, a key in the Android Keystore on the phone).
- The QR contains: the computer's device id and name, its local addresses and port, the SHA-256 fingerprint of its certificate, and a random one-time pairing token that expires after about two minutes.
- The phone connects, checks that the server certificate matches the fingerprint from the QR, and sends the token with its own device id, name and certificate fingerprint.
- The computer accepts once, stores the phone's fingerprint, and invalidates the token. Both sides now store each other's fingerprints.
- Every later connection is mutual TLS and only accepts a stored fingerprint. Anyone else on the Wi-Fi is refused.
- Unpair and a list of paired devices in Settings on both sides. No data leaves the local network, and there is no relay.

An alternative with fewer parts is a password-authenticated key exchange (SPAKE2) over plain TCP with an AEAD cipher. TLS is proposed because both platforms already have mature, audited libraries.

## Discovery

- First pairing: the QR contains the address, so no discovery is needed.
- Later syncs: mDNS (`_stackpad._tcp`) with `NsdManager` on Android and an mDNS crate on the computer, falling back to the last known address.
- Known limit: guest Wi-Fi or "client isolation" routers block device-to-device traffic, and VPNs can hide the network. The app should say so when it cannot find the other device.

## Sync protocol (draft)

1. **Hello**: protocol version, device ids, current time. Clock skew above a few minutes is reported to the user before anything is merged.
2. **Manifests**: each side sends, for every note and folder, `kind`, `id`, `updatedAt` and a deleted flag (a deletion is listed with its deletion time). No content hash: a note's `updatedAt` is kept unchanged when it is copied, so equal times mean equal notes. Size is small (tens of bytes per note).
3. **Plan**: each side works out what is new, changed or deleted on the other side since their last sync.
4. **Notes**: changed notes are sent as backup-format JSON.
5. **Media**: the media file names each transferred note uses (`mediaFileNames`) are compared by name and SHA-256; missing files are sent in chunks and can resume.
6. **Commit**: both sides apply changes in one transaction and store the sync time. An interrupted sync leaves nothing half applied and can simply be run again.

Merge rules:

- A note changed on only one side: take that side.
- Changed on both sides since the last sync: the newest `updatedAt` wins; the other copy is stored as a version in the note's history labeled as a sync conflict. A tie is decided by the larger device id so both sides agree.
- Deleted on one side and edited on the other: the later of the deletion time and the edit time wins.
- Folders follow the same rules; a note whose folder was deleted moves to no folder.
- Media files are never overwritten: a name that exists with different content is stored under a new name and the block is updated.

Session as built in batch 3c-1 (`stackpad-link`, `session.rs`): the device that connects plans for both, so the two never disagree. Order: optional `Pair` (QR code), `Hello` both ways (clock check), the server's `Manifest`, the client's `Plan` (what it wants), the server's `Content`, the client's `Push` (its content and deletions), media requests both ways, `Done` both ways. Media files are sent whole, one message each, up to 64 MiB (larger files are skipped, and a note then shows a missing picture); there are no chunks or hashes, and a file whose name already exists is never replaced. Nothing is applied until all media has arrived; applying is not one database transaction, but a stopped sync can be run again. The phone side (batch 3c-2) follows the same session: Kotlin `SyncSession`, a BouncyCastle ECDSA P-256 certificate kept in app-private storage, `SSLSocket` pinned to the PC's fingerprint, the Google code scanner for the QR, and paired computers stored with their last known addresses and port (database version 7) because discovery does not exist yet. The PC side is `SyncHost` in `stackpad-link` (batch 3c-3): `new_pairing_offer` makes the code for the QR (`qr::render`), `listen` accepts phones on a port and runs the session for each, one at a time, saving the paired list after every change. Only the primary IPv4 address is offered in the QR. The app window (batch 4a, `stackpad-app`) uses `SyncHost`: the listener starts with the app (port 48500, or any free port), the QR code is made on demand and hides after two minutes, and finished syncs refresh the list. Not built yet: discovery on the network (mDNS) so a phone finds the PC after its address changes, and editing of pictures, recordings, tables, links and text styling on the PC. Editing basics are in batch 4b: `editor.rs` (rows and changes, tested), `workspace.rs` (the open note and saving, tested with a real in-memory database). The open note is saved a second after the last change; if a sync changed or deleted it in between, the sync wins and the window says so.

Details settled in batch 3a (`stackpad-sync`, `plan.rs`):

- "Changed" means changed since the last sync of these two devices (every note counts as changed on a first sync). The peer's times are shifted by the measured clock offset (`clock.rs`); a skew above 5 minutes stops the sync.
- Deletions are remembered for 90 days (`TOMBSTONE_RETENTION_DAYS`). A device offline longer than that may bring a deleted note back.
- Moving to the trash, restoring, pinning, archiving, filing, coloring and tagging are edits and set `updatedAt` (the phone must do the same in migration 6; today it does not). Deleting a folder counts as an edit of its notes.
- The list shown to the user is sorted by `updatedAt`, so organizing a note also moves it to the top.
- Folders are copied before notes so a note finds its folder; a note whose folder does not exist here loses the folder.

Sync must be idempotent: running it twice in a row changes nothing the second time.

## Desktop feature parity and effort

| Area | Effort | Notes |
| --- | --- | --- |
| Model, JSON codec, SQLite, versions | Small | Port, with golden files from the phone to prove the same data round-trips |
| Note list, folders, tags, search, pinning, trash | Medium | Slint lists and menus |
| Text blocks with rich text (bold, italic, headings, highlights, fonts, line spacing) | **Large** | Slint's text input is plain text. A rich text editor with spans, caret, selection and IME must be built; check what the current Slint release offers before starting |
| Lists with nesting and checklists, quotes, code, prompt cards, dividers | Medium | |
| Tables with formulas | Medium | The formula engine is pure logic and ports directly |
| Pictures: show, zoom | Small | Crop, rotate, filters and markup are a separate, larger step |
| Audio | Medium | Playback first; recording needs a microphone library |
| Link previews | Small | Same fetch and parse rules |
| Math chip, LaTeX conversion | Small | Pure logic |
| Import (Keep, Markdown, Evernote, Word, PDF) and export (text, Markdown, image, PDF) | Medium | Share-sheet features become file dialogs |
| Not applicable on desktop | | Widget, Quick Settings tile, share-into-app (replace with drag and drop and "open with") |

## Phases

1. **Core and compatibility** (batch 1, written): `desktop/` Cargo workspace with `stackpad-core` with the codec and golden tests against files made by the phone app.
   Batch 2 adds `stackpad-store` (SQLite: notes, folders, trash, search, version history, backup merge).
2. **Android sync groundwork** (batch 3b): migration 5 to 6 (tombstones, folder `updatedAt`, device identity), unit tests for the merge rules.
3. **Sync protocol**: `stackpad-sync` (merge rules and messages: batch 3a, written; tested with two in-memory stores), `stackpad-link` (certificates, pairing, TLS, the session: batch 3c-1, written, tested over TLS on the loopback address) and the Android client (batch 3c-2: scanner, BouncyCastle certificate, client, settings button; then discovery), tested end to end with two in-memory stores, then over a real network.
4. **Desktop shell**: window, note list, folders, tags, search, trash, settings, and the QR screen. Read and edit as plain text first.
5. **Rich editor and block types**, one block type per step.
6. **Import and export**, then image tools.
7. **Packaging**: Windows installer, macOS app, Linux AppImage, built by GitHub Actions on all three systems; signing per platform.

Each phase is released separately and ships with its entry in the manual test checklist.

## Testing

- Golden files: backup JSON written by the phone must load in Rust and write back identically (and the other way round).
- Merge: property tests that two stores syncing in any order and with any edits end up equal, and that a second sync changes nothing.
- Protocol: a simulated network with drops and a stop in the middle of a sync.
- Manual: a checklist for pairing, resync after airplane mode, a conflict on both sides, deletion on one side, large pictures and audio, and unpairing.

## Open questions

- Locked notes: on the phone this means the screen lock. What should the computer do (ask for the computer's login, a separate password, or do not sync them)?
- Trash: should the 30-day auto-erase run on both devices, and should an erase on one device delete on the other?
- Limits: a maximum size for media transferred in one sync, and what to do on a metered connection.
- Versioning: whether the desktop app shares the phone's version number.
- Signing and distribution of the desktop builds (no store, GitHub Releases only, or also Microsoft Store and Homebrew).
