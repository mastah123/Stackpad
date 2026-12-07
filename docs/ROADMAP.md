# Roadmap

Ideas for later versions, taken from the known limitations in the [README](../README.md). Nothing here is
promised or scheduled, and none of it is built yet.

## Editing

- Drag and drop to reorder whole blocks (today: move up and move down buttons; checklist items can already be dragged).
- Text selection that continues across tables, lists and cards.
- More table functions: `IF`, text and date handling.

## Notes and data

- Undo and redo that also cover pinning, folder, tags and color, and that survive leaving the note.
- Encrypted backups, and encryption of locked notes on disk.
- Reminders at a time of day you choose (today: whole days, at 9:00).

## Export

- Image and PDF export that matches the editor even more closely (link icons, code labels, bigger bullets).
- Include audio in the Markdown export of all notes.

## Desktop and sync

- A desktop app in Rust (Slint) that syncs with the phone over Wi-Fi after a one-time QR pairing. See the [design proposal](DESKTOP.md); it will live in a `desktop/` folder of this repository.

## Quality

- More automated tests for the Android screens (today the unit tests cover the pure logic).
- Screenshots and a short demo in the README.
