<p align="center">
  <img src="docs/assets/logo.svg" width="96" alt="Stackpad logo">
</p>

<h1 align="center">Stackpad</h1>

<p align="center">
  A fast, private, block-based note app for Android.<br>
  Mix text, lists, checklists, pictures, tables, voice notes, links and prompts in one note.
</p>

<p align="center">
  <a href="https://github.com/mastah123/stackpad/releases/latest"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-4F46E5?style=for-the-badge&logo=android&logoColor=white"></a>
  <a href="https://github.com/mastah123/stackpad/releases?q=desktop"><img alt="Download for PC" src="https://img.shields.io/badge/Download-PC-0F766E?style=for-the-badge&logo=windows&logoColor=white"></a>
</p>

<p align="center">
  <a href="https://github.com/mastah123/stackpad/actions/workflows/android.yml"><img alt="Build" src="https://github.com/mastah123/stackpad/actions/workflows/android.yml/badge.svg"></a>
  <img alt="Version" src="https://img.shields.io/badge/version-2.23.0-4F46E5">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0-7F52FF">
  <img alt="License" src="https://img.shields.io/badge/license-MIT-blue">
</p>

<p align="center">
  <img src="docs/screenshots/home.png" width="23%" alt="Home screen with pinned and recent notes">
  <img src="docs/screenshots/editor.png" width="23%" alt="Editor with headings and lists">
  <img src="docs/screenshots/note-menu.png" width="23%" alt="Note menu with share, export and lock">
  <img src="docs/screenshots/dark.png" width="23%" alt="Dark theme with a picture block">
</p>

## Overview

Stackpad keeps every note as a stack of compact blocks, laid out tightly like chat messages. Each block is its own
type, so a note can be a checklist, a small spreadsheet, a voice memo and a page of text at once. Everything is stored
on the device: there is no account, no cloud sync and no analytics.

## Download

| Platform | Status | Get it |
| --- | --- | --- |
| **Android** 8.0 or newer | Available | [Download the APK](https://github.com/mastah123/stackpad/releases/latest) |
| **Windows, macOS, Linux** | Windows installer and portable exe are built when a `desktop-v` tag is pushed; macOS and Linux not packaged yet | [Desktop releases](https://github.com/mastah123/stackpad/releases?q=desktop) · [Desktop notes](docs/DESKTOP.md) |

Open the APK on your phone. Android may ask you to allow installs from your browser or file manager the first time.
Builds from every commit are also available as workflow artifacts under [Actions](https://github.com/mastah123/stackpad/actions).

The APK button opens the latest Android release. Android releases are published from `v<version>` tags and include a signed APK.
The PC button opens the separate desktop releases (tags named `desktop-v<version>`), where the Windows files
(`Stackpad-<version>-windows-setup.exe` and
`Stackpad-<version>-windows-portable.exe`) appear once the release workflow has run for a tag. The PC app syncs with the
phone over Wi-Fi by scanning a QR code.

Windows may say the installer is from an unknown publisher ("Windows protected your PC"), because the files are not code-signed yet. Choose **More info**, then **Run anyway**.

## Highlights

- **Blocks for everything**: text, bullet, numbered, letter and checkbox lists (nested up to four levels), pictures, tables with formulas, voice notes, links with previews, prompt, quote and code cards, dividers.
- **Rich text**: headings, bold, italic, underline, strikethrough, fonts, highlights and line spacing on any selection; a Math chip with exponents, indexes and grouped symbols.
- **Organize**: folders, tags, colors, pinning, search with filters, list or grid, trash, version history and per-note lock.
- **Import and export**: Google Keep, Markdown (also Obsidian and Notion), Evernote, Word and PDF in; text, Markdown, long images and PDF out; full backups and automatic backups.
- **Private by design**: local storage, optional app lock, no tracking. The internet is used only to fetch link previews.
- **Quick capture**: share text, links or pictures into Stackpad from other apps, open `.md` and `.txt` files with it, a Quick Settings tile and a home-screen widget.

## Features

### Blocks

| Block | What it does |
| --- | --- |
| **Text** | Plain lines live in one block so you can select and copy many lines at once. Any line can be H1, H2 or H3. URLs are highlighted and open when tapped. |
| **Lists** | Bullets, numbers, letters and checklists, with nesting up to four levels. Checklists have a progress tracker, drag handles, due dates with reminders, auto-sort, hide completed and delete completed. |
| **Image** | Full width, from the gallery or camera. Zoom, crop, rotate, flip, straighten, color looks, mark up, restore the original. |
| **Table** | A small spreadsheet with `+ - * /`, cell references and `SUM`, `AVERAGE`, `MIN`, `MAX`, `COUNT`. Import and export CSV. |
| **Audio** | Voice-message style row with waveform seeking, duration and 1x, 1.5x and 2x speed. |
| **Link** | Title and address with a downloaded preview picture, or the site's icon and description when there is no picture. |
| **Cards** | Prompt and code cards with a copy button, and quote cards. Each card color matches its job. |
| **Divider** | A horizontal rule between parts of a note. |

### Writing

- Format selected letters with fonts, highlight colors, line spacing and sizes; headings keep their size.
- Strikethrough and underline, kept in Markdown, previews, PDF and image exports.
- LaTeX such as `$x^2$` or `\frac{a}{b}` pasted from AI chats becomes readable symbols; the Math chip types exponents, indexes and symbols by group.
- Web addresses in text and in lists are detected and tappable.
- Undo and redo in the editor; select blocks to move, copy, delete, or send them to a new note.

### Organize

- Folders, tags and note colors, with search filters for each. Pin, archive, multi-select, trash (erased after 30 days).
- Sort by date edited, date created or title; group by none, Abc, year, week or month.
- Formatted previews on note cards in a list or a two-column grid.
- Version history (about one version every 10 minutes of editing, up to 20 per note) with restore.

### Import and export

- **Import**: Google Keep Takeout, Markdown and text (also Obsidian and Notion), Evernote `.enex`, Word `.docx` and PDF.
- **Share**: copy, plain text, Markdown, a long picture (saved to your gallery) or a PDF, with options for theme, text size, pictures, clean-up, title and details.
- **Backup**: full zip backup and restore (merges without overwriting newer edits), Markdown export of all notes, and automatic daily or weekly backups to a folder you choose.

### Everywhere

- Share into Stackpad from other apps, open `.md`, `.markdown` and `.txt` files directly, Quick Settings tile and a home-screen widget.
- App lock with fingerprint, face or screen lock, a hidden preview in recent apps, and lock for a single note.
- Plus Jakarta Sans, Lucide icons, a warm light theme and a dark theme, with motion on lists, menus and screens.

## Tech stack

- Kotlin, Jetpack Compose (Material 3)
- Room for local storage, DataStore for settings
- kotlinx.serialization for block content
- Coil for images, MediaRecorder / MediaPlayer for audio
- GitHub Actions for CI and release signing

All data stays on the device. There is no account, no cloud sync and no analytics.

## Architecture

```
app/src/main/java/com/stackpad/app/
├── data/            Room database, repository, media files, settings
│   ├── model/       Block types and note models
│   ├── db/          Entities, DAOs, database and migrations
│   ├── media/       Image and audio file storage
│   ├── backup/      Backup file models and the zip export/restore
│   └── prefs/       Theme, sort and security preferences
├── domain/          Pure Kotlin logic (unit tested)
│   ├── backup/      Backup format rules and merge decision
│   ├── export/      Markdown and plain-text note export
│   ├── formula/     Spreadsheet formula evaluator
│   ├── history/     Undo/redo stacks
│   ├── image/       Zoom and pan limits, picture editing maths (crop, rotate, flip, straighten)
│   ├── reminders/   Due dates and reminder planning
│   ├── notes/       Sorting, filtering, tags, folder names, trash policy
│   ├── security/    When the app lock re-locks
│   ├── sheet/       Table edit operations
│   └── text/        Span editing, URL detection, list markers
├── audio/           Recorder, player, playback speed, waveform helpers
├── notifications/   Reminder alarms and notifications
├── security/        App lock controller and device credential check
├── widget/          Home-screen widget
├── ui/
│   ├── theme/       Colors, compact typography
│   ├── components/  Shared widgets
│   ├── notes/       Note list screen, side menu, filters, sort
│   ├── trash/       Trash screen
│   ├── settings/    Backup, restore, app lock and about
│   ├── lock/        Lock screen
│   ├── editor/      Editor screen, toolbars, one view per block type
│   └── navigation/
└── util/            Formatting and intent helpers
```

Each block type has its own view file and its own pure logic, so a block can change without touching the others.

## Build

Requirements: JDK 17 and the Android SDK (Android Studio sets this up).

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # debug APK in app/build/outputs/apk/debug/
```

The app version lives in `gradle.properties` (`VERSION_NAME`, `VERSION_CODE`).

### CI and releases

`.github/workflows/android.yml` runs on every push and pull request to `master`. It runs the unit tests, builds a debug APK, and uploads it as a workflow artifact. When the signing secrets exist, it also builds a signed release APK and AAB. `.github/workflows/android-release.yml` publishes a signed APK to the Android release when a `v<version>` tag matching `VERSION_NAME` is pushed. Desktop releases use separate `desktop-v<version>` tags and do not replace the latest Android release.

To enable signed builds, add four repository secrets. Step-by-step instructions are in [docs/SIGNING.md](docs/SIGNING.md). No secret is ever stored in the repository.

## Testing

Unit tests cover the formula evaluator, span editing, URL handling, list markers, table operations, waveform helpers, block serialization, table functions, due dates and reminder planning, image zoom limits, audio speed, note sorting and filtering, tags, trash timing, undo history, word counting, note previews, picture editing maths, Keep import rules, Markdown, Evernote, Word and PDF import parsing, CSV reading and writing, picture looks and sizes, version history rules, text runs and line headings, share-in planning, Markdown archive naming, backup retention, checklist sorting and counting, note export (text, image/PDF layout and pagination), backup rules and app-lock timing. A manual checklist for everything else (UI, audio, camera) is in [docs/TESTING.md](docs/TESTING.md).

## Known limitations

- Auto-capitalization uses the keyboard's own setting, so it depends on your keyboard app.
- Backspace-at-start merging relies on the keyboard sending a delete key event, which most keyboards do.
- Inline links are detected automatically from typed or pasted URLs. Tapping a link opens it, so to edit a link, tap just outside it.
- Undo and redo cover the title and blocks, not pinning, folder, tags or color. History is cleared when you leave the note.
- Table functions are `SUM`, `AVERAGE`, `MIN`, `MAX` and `COUNT`. There is no `IF`, text or date handling.
- Due dates are whole days. Reminders fire at 9:00 and may arrive a little late when the phone is idle (inexact alarms), and nothing is shown if notifications are off for the app.
- Notes are local only; uninstalling the app deletes them unless you exported a backup. Backups are not encrypted, so keep the zip somewhere safe. Restoring adds and updates notes but never deletes any, and a note deleted on this phone comes back if it is in the backup.
- Note lock and app lock use the phone's screen lock to gate the app. They do not encrypt notes on disk, and backups are not encrypted either, so a locked note's content is readable in a backup file.
- Whole blocks are reordered with move up and move down buttons (no drag and drop between blocks; checklist items can be dragged). Block selection copies whole blocks; dragging a text selection across a table or list is not possible (select the blocks instead).
- App lock uses the phone's screen lock. If that lock is removed from the phone, app lock turns itself off. It locks again after 30 seconds in the background. It does not encrypt the notes on disk.
- The widget shows the most recently edited note and refreshes when you leave the app and about every 30 minutes.
- Recording stops automatically after 10 minutes.

## Documentation

- [CHANGELOG](CHANGELOG.md): what changed in each version
- [Manual test checklist](docs/TESTING.md)
- [Signing setup](docs/SIGNING.md)
- [Roadmap](docs/ROADMAP.md)
- [Desktop app and Wi-Fi sync (proposal)](docs/DESKTOP.md)

## License

[MIT](LICENSE)

PDF import uses [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache License 2.0).
