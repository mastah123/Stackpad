# Testing

## Automated

```bash
./gradlew testDebugUnitTest
```

Covers: formula evaluator, span editing, URL detection/validation, list markers, table operations, waveform helpers, block JSON serialization, table functions, due dates and reminder planning, image zoom limits, audio speed, note sorting and filtering, tags, trash timing, and undo history, word counting, note previews, picture editing maths (crop, rotate, flip, straighten, undo), Keep import rules, Markdown, Evernote, Word and PDF import parsing, note export, and the image/PDF layout and pagination.

## Manual checklist (run on a device or emulator, Android 8.0+)

### Notes
- [ ] Create a note, type a title and some text, press back. It appears in the list.
- [ ] Create a note and leave it empty. It is **not** saved.
- [ ] Reopen a note. Content is exactly as left.
- [ ] Search by a word from the title, then by a word from the body. Matching notes show; clearing search shows all.
- [ ] Search for `%` or `_`. It matches literally (no wildcard behaviour).
- [ ] Pin a note from the list and from the editor. Pinned notes move to the top under "Pinned".
- [ ] Upgrade from 1.1.0 (install over it): every existing note is still there, unchanged, with no folder, tags or color.

### Text
- [ ] Type a line, press Enter, type another. Both lines are in the same block: press and hold, drag the selection handles over several lines, and Copy gets all of them.
- [ ] Make line 1 H1, line 2 H2, line 3 H3 and line 4 normal. Each keeps its own size; changing one does not change the others. A heading line next to body lines looks right (no clipped or overlapping text).
- [ ] Tapping the active heading button again returns that line to normal. Select three lines and tap H2: all three become H2; tap H2 again: all go back to normal.
- [ ] Type at the end of a heading line: the new text is part of the heading. Press Enter at the end of a heading: the next line is normal text. Press Enter in the middle of a heading: both halves are headings.
- [ ] On an empty line tap H1, then type: the text is H1. Move the cursor away before typing: the choice is dropped.
- [ ] Backspace at the start of a line joins it with the line above. Paste several lines: they all stay in the block.
- [ ] Text, then a table, then text: three blocks. With the cursor in the middle of a text, add a table (+ menu): the text splits at the cursor and the table sits between. Delete the table: the two texts join into one with no lost lines. Same with a list, checklist, picture and card.
- [ ] Open a note made before this version (many one-line blocks): the lines are in one block, headings keep their size, and bold/italic are where they were.
- [ ] Select blocks (3-dot menu), tick the first and last block, tap "Select everything between": everything in between is selected; Copy pastes text and the table together.
- [ ] Select a word and tap bold, italic, underline. Buttons light up when the selection has the style; tapping again removes it.
- [ ] With only the cursor (nothing selected), tap Bold, then type. The new text is bold. Tap Bold again and type. The text is normal.
- [ ] Type at the end of a bold word. New text stays bold; move the cursor elsewhere and the style choice resets.
- [ ] Paste several lines. They become several blocks.
- [ ] Press Backspace at the start of a line. It merges into the line above, keeping the text and formatting.
- [ ] Start a new sentence in the title, a text line, a list item, a checklist item and a prompt. The first letter is capitalized by the keyboard (if your keyboard has auto-capitalization on).
- [ ] The search box, URL field and table cells do **not** auto-capitalize.
- [ ] Type before, inside and after a styled word. Styling stays on the right characters.
- [ ] Type `https://example.com` or `www.example.com`. It is highlighted. Tapping it opens the browser. Tapping plain text next to it just places the cursor. A long press on a link selects text and does not open it.
- [ ] Press Backspace in an empty text line. It is removed and focus moves up.

### Undo and redo
- [ ] Type a few words, tap Undo. The burst of typing is removed in one step; Redo brings it back.
- [ ] Undo/Redo are disabled when there is nothing to undo/redo.
- [ ] Add a block, remove a block, change a heading level: each can be undone and redone.
- [ ] Remove an image or an audio block, then Undo. The image or audio comes back and still plays.
- [ ] Remove an image, leave the note, reopen it. The image is gone for good.
- [ ] Undo then type something new. Redo becomes disabled.
- [ ] Undo and redo with a checklist, a list and a table in the note. They show the restored content correctly.

### Quote, code and divider
- [ ] Add a Quote: it is italic with an accent bar, and the "x" removes it.
- [ ] Add a Code block: monospace, no auto-capitalization. Copy puts the text on the clipboard and shows "Copied to clipboard."; the "x" removes it.
- [ ] Add a Divider: a thin line appears and the "x" removes it. A note that only has a divider is saved.
- [ ] Quote and code text is found by search.

### List and grid, cards, info line
- [ ] Note list top bar: the layout button switches between list and a two-column grid. Cards in the grid have different heights (longer previews). Pinned and Notes labels span both columns. Selection by long-press, pin and opening work in both. The choice survives restarting the app.
- [ ] Note cards have a pin button but no delete button. Long-press, select, and the trash icon in the selection bar still move notes to the trash with Undo.
- [ ] Editor: under the title a small faded line shows "N words · Created <date, time>". Typing updates the count; "1 word" is singular. Old notes show their original creation date.
- [ ] Block colors: checklist green, table teal, link blue, prompt purple, quote amber, code slate, audio rose. Check both light and dark themes: text stays readable.

### More imports (Markdown, text, Evernote, Word, PDF)
- [ ] Settings > Import > Markdown and text: pick two `.md` files and a `.txt` file at once. Three notes appear: `# Title` or front matter title is the note title (a `.txt` uses the file name); headings, bold/italic, bullet/numbered lists, `- [x]` tasks, quotes, code blocks, rules and tables look right.
- [ ] Pick a `.zip` of Markdown with an `images` folder (Obsidian or Notion export): notes import and their pictures show. Names with spaces or `%20` work.
- [ ] Pick a loose `.md` whose pictures are local files: the note imports and the message counts the pictures as skipped.
- [ ] Import the same files again: "0 imported, N already imported". Change a file's text and import it: it is added as a new note.
- [ ] Evernote: export a notebook as `.enex`, pick it. Checkboxes keep their ticks, lists, tables, tags and dates carry over, pictures show; PDFs or audio attached in Evernote are counted as skipped.
- [ ] Word: pick a `.docx` with headings, bold text, a bullet list, a numbered list, a table and a picture. All appear in order. A damaged `.docx` is counted as "could not be read" and the others still import.
- [ ] PDF with text (an article or a letter): headings, paragraphs and lists are readable; page numbers and repeated headers are not there; a word split by a hyphen at a line end is joined. A multi-column or table-heavy PDF may come out in a mixed order (known limit).
- [ ] PDF without text (a scan): a note with one picture per page. A PDF with more than 50 pages is cut at 50 and the message says how many were left out.
- [ ] A password-protected or damaged PDF is counted as "could not be read" and nothing crashes.
- [ ] Pick a file of the wrong type (for example a photo) for any row: "No notes were found in the chosen files".
- [ ] Release build: PDF import still works (it uses a library that minification must not break).

### Google Keep import
- [ ] Export Keep from takeout.google.com (only Keep) and copy the zip to the phone. Settings > Import > Google Keep > pick the zip. A message says how many notes and pictures were imported.
- [ ] Text notes keep title and text; list notes become a checklist with the same ticks; labels become tags; colors map (red, orange, yellow, green, teal, blue/cerulean, purple, pink; others have no color); pinned notes are pinned; links appear as link blocks; photos appear at the top of the note.
- [ ] Dates: sort by last edited and open a note's info line: they show Keep's original dates, not today.
- [ ] Import the same zip again: "0 imported, N already imported"; nothing is duplicated and edits you made after the first import stay.
- [ ] Notes in Keep's trash, audio notes and drawings are skipped and counted in the message. Archived notes are imported.
- [ ] Choose a non-zip file (a photo, a Stackpad backup): a clear error and no new notes. Choose a Stackpad backup zip: "No notes were found in the chosen files".
- [ ] Imported notes with photos show thumbnails in the list and open normally; deleting an imported note leaves no stray files.

### Note previews
- [ ] A note with a heading, bold text, a bullet list, a checklist, a quote, code, a prompt, a link, a table, an audio clip and a picture shows each of them in its own style on its card (checklist green with boxes, table teal grid, quote amber bar, code slate, prompt purple, link blue, audio rose pill). Done checklist items are struck through.
- [ ] Long notes are cut off with a fade at the bottom; grid cards show more than list cards. Very long tables show only the first rows, long checklists the first four tasks.
- [ ] A note with a photo shows a small cropped picture; scroll quickly through 50+ notes with photos: no stutter, and pictures appear within a moment. The first time is slower (thumbnails are made), later times are instant.
- [ ] Rotated camera photos appear upright in the preview.
- [ ] Edit a note and go back: its preview updates. Locked notes show only the lock icon and title. While searching, cards show the highlighted text snippet instead.

### Folders, tags and colors
- [ ] The 3-dot menu has no Note options and no folder choice. Color opens in place below the dots, with a Back row; picking a color applies it and closes the menu.
- [ ] Side menu, Folders: a small grid of tiles (All, No folder, each folder, New folder) appears above the notes, with no tag row. Selecting a tile filters the list and the title shows the folder name.
- [ ] With a folder selected, Rename and Delete icons appear in the top bar next to the sort button (there is no Edit tile). Rename changes the title; Delete asks first, and afterwards its notes remain under "No folder". The icons are gone when no folder is selected.
- [ ] With a folder selected, tap the + button and type something: the new note is in that folder (check in the list). Leaving the new note empty saves nothing. With All or No folder selected, new notes have no folder.
- [ ] With many folders the grid scrolls on its own without pushing the notes off screen.
- [ ] Add tags to a note (type and press Done or Add; also try `#Work` and `Two Words`). They appear lowercase as `#work` and `#two-words`. Adding the same tag again does nothing. The 11th tag cannot be added. Tapping a tag above the title (its X) removes it.
- [ ] A note with tags shows them as chips in a row above its title; tapping one removes it.
- [ ] Tag chip in the add bar: opens a row with "+" and every tag in use. The note's tags are highlighted; tapping a tag adds or removes it; "+" asks for a name and adds the tag. The row stays open after each tap.
- [ ] Side menu, Tags: tags appear in one horizontal scrolling row with counts, and no folder grid. Selecting one filters the list and the title shows `#tag`; selecting it again clears it.
- [ ] Searching for a tag name finds the note.
- [ ] Pick each color. The note card in the list is tinted; "No color" removes the tint. Colors look right in light and dark theme.
- [ ] The 3-dot icon is tinted when the note has a color.
- [ ] An empty filter result shows "No notes here. Try another folder or tag."

### Trash
- [ ] Long-press a note and tap the trash icon in the selection bar: the note leaves the list and a snackbar offers Undo. Undo brings it back.
- [ ] Delete from the editor: a confirmation appears, then you return to the list and the note is in the trash.
- [ ] Open Trash from the top bar. The note shows how many days are left (30 days for a fresh one).
- [ ] Restore returns the note to the list with its content, images, audio, folder, tags and color.
- [ ] Delete forever (with confirmation) removes it; images and audio files are deleted too.
- [ ] Empty (with confirmation) removes everything in the trash. The button is disabled when the trash is empty.
- [ ] Trashed notes do not appear in the list, search or tag counts.
- [ ] A note trashed more than 30 days ago is erased the next time the app starts (set the phone date forward more than 30 days to try this).

### Sync groundwork (database 6)
- [ ] Update over a build that has notes and folders: the app opens, every note and folder is still there, nothing is missing or reset.
- [ ] Pin, color, tag, archive, trash, restore and file a note: each moves it to the top of its list (it counts as an edit now).
- [ ] Rename a folder, then delete it: its notes stay and show no folder.
- [ ] Empty the trash and delete a folder: no error and the app keeps working (deletions are remembered for later sync).
- [ ] Back up and restore: folders and notes come back unchanged.

### Sync with PC (needs the desktop app with a listening server, a later batch)
- [ ] Settings > Sync > "Sync between PC and mobile" opens the Sync screen with a short explanation, "Scan pairing QR code" and "No computer is paired yet."
- [ ] Scanning something that is not a Stackpad pairing code says so and pairs nothing.
- [ ] Scanning the PC's QR code (both apps open, same Wi-Fi) pairs, syncs and shows a result with counts; the PC appears under Paired computers with the last sync time.
- [ ] Notes, folders, tags, colors, pictures and recordings made on either side appear on the other after "Sync now".
- [ ] Editing the same note on both sides keeps the newest and the other copy in Version history.
- [ ] Deleting a note forever (or a folder) on one side removes it on the other after the next sync.
- [ ] With the PC app closed or on another network, "Sync now" explains it could not reach the computer and nothing changes.
- [ ] "Forget" asks for confirmation; afterwards the computer is gone from the list and notes are unchanged.
- [ ] A phone clock more than 5 minutes off the PC's stops the sync with a clear message.

### Desktop app window (needs a build from the Desktop workflow)
- [ ] The window opens with Notes, Archive and Trash tabs; each shows the right notes (or "No notes here.").
- [ ] Typing in Search filters the list; clearing it brings the list back; switching tabs clears the search.
- [ ] Clicking a note shows its title, edit date and content: headings, bullet/numbered lists, checklists with ☐/☑, code, quotes, dividers.
- [ ] Pictures and recordings show as [Picture] and [Recording m:ss]; a locked note shows only the notice.
- [ ] "Sync with phone" opens the panel; "Show pairing code" shows a QR code that the phone scans; it hides after 2 minutes or with "Hide code".
- [ ] After pairing, the phone is listed with its last sync; "Forget" removes it.
- [ ] After a sync the status line reports the counts and the lists refresh.
- [ ] "New note" opens an empty note; typing a title and text saves it by itself (it appears in the list within about a second); a note left empty is never saved.
- [ ] Add each block type from the bottom row (Text, Bullets, Numbers, Checklist, Quote, Code, Divider); each can be typed in, moved with ▲ ▼ and deleted with ✕; "H" on a text block cycles paragraph and headings.
- [ ] Checklist: ☐/☑ ticks an item, "+ Add item" adds one, ✕ removes one; removing the last item of a bullet list removes the list.
- [ ] Editing the text of a note that has bold/italic made on the phone keeps the formatting in place after the next sync to the phone.
- [ ] Pin, Archive, Move to trash, Restore: the note moves between tabs and syncs to the phone. "Delete forever" needs a second click.
- [ ] Tags (press Enter) and the folder box change the note; "Add" creates a folder; the folder filter above the search lists only that folder.
- [ ] Switching notes or closing the window within a second of typing does not lose the text.
- [ ] Pictures, recordings, links, tables and locked notes show as notices and cannot be edited.

### Side menu
- [ ] The top-left of the note list is a menu button. Tapping it, or swiping from the left edge, opens a thin side bar with the Stackpad logo (the same picture as the app icon), All, Pinned, Folders, Tags, Trash and Settings. Tapping outside it closes it.
- [ ] All shows every note with the title "All notes" and no folder or tag bars.
- [ ] Pinned shows only pinned notes, titled "Pinned", with no folder or tag bars.
- [ ] Folders and Tags behave as described under "Folders, tags and colors". Switching views clears the previous filter.
- [ ] Trash opens the trash screen; Settings opens settings.
- [ ] The menu is thin but readable in portrait and landscape, light and dark; TalkBack announces each item with its label.

### Caret and selection checkbox
- [ ] In a long note, type on a line near the bottom with the keyboard open, then open the + or Tag row: the line with the cursor scrolls up so the cursor is never hidden behind the chips or option row. Same in a list, a checklist, a quote and the title.
- [ ] Select blocks: every block (a one-line text, a tall image, a table) has the same 24 dp checkbox in the same left column.

### Select blocks and note lock
- [ ] Menu, Select blocks: the bottom bars disappear, each block gets a checkbox, and tapping a block selects it without opening the keyboard. The top bar shows "N selected".
- [ ] Select all selects every block. Copy selected copies them in note order; paste elsewhere. Copy is disabled with nothing selected. Close or the back button leaves selection mode.
- [ ] With a screen lock set: Menu, Lock note asks you to unlock, then shows "Note locked". In the list the note has a lock icon and no preview, and searching for words inside it does not find it (its title still does).
- [ ] Open a locked note: a lock screen shows and the prompt opens; the note's text is not visible. Cancel keeps the lock screen; Unlock asks again. Back works.
- [ ] After unlocking, leave the app for over 30 seconds and return: the note is locked again. Under 30 seconds: still open.
- [ ] Menu, Remove note lock asks you to unlock; afterwards the preview and search work again.
- [ ] A locked note with a due-date item shows a generic reminder ("Checklist item", "Due today") without its text; tapping it asks to unlock.
- [ ] With the widget on a locked latest note, it shows "Locked note".
- [ ] Without any phone screen lock, Lock note says to set one first. Updating from 1.5.0 keeps all notes unlocked and nothing is lost.

### Reorder blocks, search and multi-select
- [ ] In a note with several blocks, Menu, Select blocks, select one block in the middle. Move up and Move down move it one step each time; the selection stays so you can press again. At the top, Move up is disabled; at the bottom, Move down is.
- [ ] Select two neighbouring blocks: they move together and keep their order. Select two separate blocks: each moves one step. Undo reverses a move; Redo repeats it.
- [ ] Move an image, a table, an audio note and a checklist: they still work and keep their content afterwards. Leave the note and reopen it: the order is kept.
- [ ] Search with two words that are in different places (for example one in the title and one in the body, or in any order): the note is found. A word that is nowhere makes it disappear.
- [ ] Matches are highlighted in the title, preview and tags. For a word far down a long note, the preview shows the text around it with "…".
- [ ] Searching for `%` or `_` still matches literally.
- [ ] While searching, the chips Folder, Tag and Color appear. Each opens a menu; picking one narrows the results; "Clear filters" removes them. A color filter also works with an empty search box (the chips stay visible while it is set).
- [ ] In the Folders and Tags views the search chips are not shown (those views have their own bars), but search still works.
- [ ] Searching with no results and a filter set says "No notes match … with these filters."
- [ ] Long-press a note: selection starts, the top bar shows "1 selected", the + button and the side-menu swipe are disabled. Tap other notes to add or remove them; unselecting the last one ends selection. Back leaves selection.
- [ ] Select all, then Pin: all become pinned (the icon changes to unpin when all selected are pinned) and selection ends.
- [ ] More menu, Move to folder: pick a folder or "No folder"; the notes move and their order in the list does not change.
- [ ] More menu, Add tag: type `Work`; every selected note gets `#work`. A note that already has it or has 10 tags is left alone, without errors.
- [ ] Trash with several selected: they all go to the trash with one message "N notes moved to trash." and Undo brings all of them back.
- [ ] A locked note can be selected, pinned, moved and trashed without being opened.

### Share options (image and PDF)
- [ ] 3-dot menu > Share > Image: a **Share options** sheet opens first with Look (open), Clean up and Details (collapsed) sections. Tap a header to open or close it. **Share** exports with the choices; Cancel exports nothing.
- [ ] Share > **Share options** (below PDF) opens the same sheet with a **Save** button and shares nothing.
- [ ] Tick **Don't show this again**, then Share: the next Image or PDF share goes straight through with the saved choices; reopen Share > Share options, untick it, Save: the sheet shows before sharing again. Close and reopen the app: choices and the tick are remembered.
- [ ] Look: Dark gives a dark page with readable text and cards; Match app follows the app's theme; Light is white. Turn Note color off on a colored note: the page is plain. Small/Medium/Large change the text size. Include pictures off leaves pictures out. Hide completed tasks hides ticked tasks (and a checklist with all tasks done). PDF: Letter page size and page numbers ("2 / 5") appear.
- [ ] Clean up, with a note that has an empty text line, an empty list item, a blank checklist item, an empty table row and an empty quote/code/link card: with nothing ticked, they all appear as in the note. Each tick removes only its own kind and nothing else.
- [ ] Details: Word count, Dates and Tags show as small lines under the title; Title off hides the title; Footer adds "Made with Stackpad" centered at the end.
- [ ] Layout: compare the image with the note on screen. Text sizes, headings, the list markers (numbers right-aligned in a column, a long item wrapping under its text), checklist card with title, done count and progress bar, and pictures at the full page width all look the same. No "x", handles or buttons appear.
- [ ] A photo taken in portrait with the camera appears upright in the exported image and PDF.

### Share
- [ ] In a note with a title, headings, bold/italic, a list, a checklist with a due date, a table with a formula, a link, a quote, code and a divider, open the 3-dot menu, Share, Markdown. The share sheet opens; paste into a notes app: `#` title, `-` bullets, `- [ ]` checklist, a table with the calculated value, fenced code, `>` quote and `---`.
- [ ] Share, Text: no Markdown symbols except what you typed, lists use their own markers.
- [ ] An image shows as `[Image]` (old captions are not exported). An audio note shows its length.
- [ ] Sharing an empty note shows "This note is empty" and opens nothing.
- [ ] Share, Copy copies the whole note as plain text. Back returns to the main menu.
- [ ] Share, Image: a message says it was saved to the gallery, the share sheet opens, and the picture is in the gallery album "Stackpad". Check title, headings, bold/italic, list markers, checklist card (green, boxes drawn, ticks on done items struck through), table (teal header and grid, calculated values), quote (amber bar), prompt (purple outline), code (slate, monospaced), link (blue), audio (rose pill with play button), divider and full-width pictures. A colored note gives a lightly tinted page. On Android 9 or older: the storage permission is asked once; deny it and the image is still shared with a message.
- [ ] Share, PDF: the file picker opens with the note title as the name; after choosing a place the PDF is saved there ("PDF saved") and the share sheet opens; cancelling the picker does nothing. Same look as the image. A4 pages; blocks are not cut in half unless taller than a page; pictures fit the page width. Try a note with many blocks (several pages) and one empty note (message, nothing shared).
- [ ] A very long note shows "too long for one image" for Image and still works as PDF.
- [ ] The menu also has Move to trash, which still asks for confirmation.

### Backup and restore
- [ ] Side menu, Settings, Export backup. Pick a place; a snackbar says how many notes were saved. Open the zip on a computer: it has `backup.json` and a `media` folder with your images and audio.
- [ ] Trash a note, then export. Make sure the trashed note is also in the backup (it returns to the trash on restore).
- [ ] Edit a note after exporting, then Restore from that backup: the snackbar says it was skipped, and your newer edit is kept.
- [ ] Delete a note forever, then restore the backup: the note, its images and audio come back; counts say 1 added.
- [ ] Restore the same backup twice: the second time everything is skipped.
- [ ] Choose a random file (a photo or a text file) to restore: "This file is not a Stackpad backup." and nothing changes.
- [ ] Notes with checklist due dates in the future get their reminders again after a restore.
- [ ] Backing out of the file picker does nothing and shows no error.

### App lock
- [ ] With no screen lock on the phone, turning on App lock says to set one first.
- [ ] With a screen lock, turn on App lock: you must unlock first, and the switch turns on.
- [ ] Press Home, wait over 30 seconds, return: the lock screen appears and the unlock prompt opens. Unlocking opens the app exactly where you left it.
- [ ] Return within 30 seconds: no lock.
- [ ] Cancel the prompt: the lock screen stays; the Unlock button asks again.
- [ ] The recent-apps screen shows no preview of the app, and a screenshot is blocked while the lock is on.
- [ ] Force-stop and open the app: it opens locked.
- [ ] Turn App lock off in Settings (unlock required): the preview and screenshots work again.
- [ ] Remove the phone's screen lock, return to Stackpad: it opens without a lock and the switch is off.

### Widget
- [ ] Add the Stackpad widget from the home-screen widget list. It shows the logo, "Latest note" with a title, and a + button.
- [ ] Tap the + button: Stackpad opens on a new empty note. Tap the widget body: it opens the latest note.
- [ ] Edit a note's title, press Home: the widget shows the new title within a moment.
- [ ] With no notes it says "No notes yet". With App lock on it says "Locked" and tapping opens the lock screen.
- [ ] Rotate the phone after opening from the widget: no second empty note appears.
- [ ] Dark mode changes the widget colors.

### Sorting
- [ ] Sort menu: Last edited, Date created and Title each reorder the list. Pinned notes always stay on top. Title order ignores upper/lower case and puts untitled notes last.
- [ ] The chosen sort is kept after restarting the app.

### Lists
- [ ] Tap **List**. An option row (same look as the text format toolbar) shows Bullets, Numbers, Letters and Checklist, the List chip is highlighted, and each option adds the right block and closes the row. Tapping List again closes the row.
- [ ] Tap **Image**. An option row shows "Gallery" and "Photo"; each works and closes the row. Tapping another chip closes the row.
- [ ] Add bullets, numbers and letters. Press Enter to add items; Backspace on an empty item removes it.
- [ ] Add more than 10 numbered items and more than 26 lettered items (`10.`, `aa.`). Text stays aligned.
- [ ] Type a very long item. Wrapped lines stay under the item text, not under the marker.
- [ ] The "x" removes the whole list.

### Checklist
- [ ] Check and uncheck items. The progress bar and `done/total` count update.
- [ ] Drag an item by its handle to reorder; the order is kept after reopening the note.
- [ ] "Add item" and Enter add items; Backspace on an empty item removes it.
- [ ] The "x" removes the whole checklist.
- [ ] The count shows a percentage, e.g. `2/5 · 40%`, and an empty checklist shows `0/0 · 0%`.
- [ ] Three-dot menu, **Auto-sort done items** on: ticking an item slides it to the bottom; unticking brings it back above the done ones; "Add item" adds above the done items. Switch it off: ticking no longer moves items.
- [ ] **Hide completed** on: done items fold away and "N done · Show" appears; tapping it shows them again. Ticking an item hides it right away. The items are still there after reopening, in share and in search.
- [ ] **Done items to the bottom** is disabled when already sorted. **Sort by due date** orders by date (undated after dated, done last) and is disabled when already in that order.
- [ ] **Uncheck all** and **Delete completed** are disabled when nothing is done. After either, the message has an Undo button that restores the items; the top Undo does the same.
- [ ] Dragging an item still works with auto-sort on and off.
- [ ] Tap the calendar button on an item, pick a date and Save. Android 13+: a notification permission prompt appears the first time. The date chip shows "Today", "Tomorrow" or e.g. `Nov 20`.
- [ ] Tap the chip to change the date, and "Remove date" to clear it.
- [ ] Set a past date on an unchecked item: the chip is highlighted as overdue. Check the item: the highlight goes away.
- [ ] Deny the notification permission: a message explains that reminders are off, and the date is still saved.
- [ ] Reminder delivery: set a due date for tomorrow, then set the phone clock to 9:00 tomorrow (or wait). A notification shows the item text and note title; tapping it opens the note. (It may arrive a few minutes late when the phone is idle.)
- [ ] Check the item before the reminder time, clear its date, delete its checklist, or move the note to the trash: no notification arrives. Restore the note from the trash: the reminder is back.
- [ ] Restart the phone with a pending reminder: it still fires.

### Picture editor
- [ ] Image block: tap the crop icon at the top left: the editor opens (after an edit it opens a menu with Edit picture and Restore original). Tap the picture, then the crop icon at the top left of the full-screen view: the editor opens too.
- [ ] Crop, free: drag a corner, an edge and the inside of the frame. It cannot leave the picture or become tiny. The area outside is dimmed and a thirds grid shows.
- [ ] Crop shapes: choose 1:1, 4:3, 3:4, 16:9, 9:16 and Original. The frame takes that shape; only the corners resize it and the shape holds. Free allows any shape again.
- [ ] Rotate left and right, flip horizontally and vertically on a photo with text: each does what the icon says, the crop frame follows the picture, and a fixed shape stays selected.
- [ ] Straighten: drag the slider both ways. The picture turns, never shows empty corners, and the label shows the angle; near 0 it snaps to 0°. Flipping after straightening keeps the picture level the same way.
- [ ] Undo steps back one change at a time; Reset returns to the opened picture and can itself be undone. Save is disabled until something changed.
- [ ] Save: the note shows the edited picture (also in the list and grid previews and in image/PDF exports). Edit it again and save: still works.
- [ ] Restore original: the first picture is back; the edit can be undone with the note's undo. After restoring, edit and save again: works.
- [ ] Close the editor with unsaved changes (X or back): "Discard changes?" appears; Keep editing stays, Discard closes.
- [ ] A phone photo taken in portrait (with EXIF rotation) opens upright in the editor and saves upright.
- [ ] A very large photo (12 MP or more) saves without the app closing; if memory runs out a message says the picture could not be saved.
- [ ] Back up and restore: an edited picture comes back edited, and Restore original still works. Delete the note: no stray picture files are left.

### Picture extras
- [ ] Edit picture, Adjust tab: tap each Look (Mono, Sepia, Vivid, Cool, Warm): the preview changes at once; Original removes it. Save: the saved picture has the same look.
- [ ] Size: pick Small, save: the picture is smaller on screen sharpness and in file size than Original. A picture already smaller than the limit is not enlarged.
- [ ] Mark up tab: Draw and Highlight with different colours and sizes; the highlighter is see-through. Blur and Pixelate: drag a box; the region is hidden in the preview. Text: tap, type, Add; multi-line text works. Save: everything appears at the same place and size in the saved picture.
- [ ] Undo removes the last mark; the bin button removes all marks; Reset clears everything.
- [ ] With marks on, go to Adjust and rotate or crop: a message says the marks were removed.
- [ ] Mark up with a rotated or cropped picture: marks land where you touch.
- [ ] Picture menu, Copy text from picture, on a photo of printed text: "Reading the text" appears, then the text is added below the picture. On a picture without text: "No text found". Works without internet.
- [ ] Menu still shows Edit picture, and Restore original only after an edit.

### Image
- [ ] Add from the gallery. The image is full width.
- [ ] Add from the camera. Cancelling the camera adds nothing.
- [ ] The "x" removes the image.
- [ ] Tap the image: it opens full screen. Pinch to zoom, drag to pan while zoomed (the image cannot be dragged away from the screen edges), double-tap to zoom in and out. Close button and the back gesture both close it.
- [ ] Images have no caption option anywhere: no caption field, none shown under old pictures or in the full-screen view, and none in search or exports.

### Table
- [ ] Tap a cell and type `2`, in another `3`, in a third `=A1+B1`. The result shows `5` when not editing.
- [ ] Try `=2+3*4` (14), `=(2+3)*4` (20), `=1/0` (`#DIV/0!`), `=A1` inside A1 (`#CYCLE!`), `=2+` (`#ERR!`).
- [ ] Table rows and columns are changed with the handles (see "Table handles (2.19.0)"). The table scrolls sideways when wide.
- [ ] Three-dot menu, **Export CSV**: the share sheet opens with `table.csv`. Open it in a spreadsheet app: values match (formulas show their results, text with commas and quotes is intact, accents are correct).
- [ ] **Import CSV**: pick a comma, a semicolon and a tab separated file; the table is replaced and shows the data. A message offers Undo, which restores the old table.
- [ ] Import a file with more than 50 rows or 12 columns: the message says extra rows or columns were left out. Import an empty file or a picture: "Could not read that file as a table" and the table is unchanged.
- [ ] Put `1`, `2`, `3`, `4` in A1:A4 and `=SUM(A1:A4)` elsewhere: `10`. Try `=AVERAGE(A1:A4)` (2.5), `=MIN(A1:A4)`, `=MAX(A1:A4)`, `=COUNT(A1:A4)` (4), and lower-case `=sum(a1:a4)`.
- [ ] Mixed arguments: `=SUM(A1:A4, 5, A1*2)` (17). Nested: `=MAX(SUM(A1:A2), A4)`. A text or blank cell inside a range is skipped.
- [ ] Errors: `=FOO(A1)` shows `#NAME?`, `=SUM(A1:A4` shows `#ERR!`, `=SUM(A1:A99)` shows `#REF!`, `=AVERAGE(B1:B2)` over blank cells shows `#DIV/0!`, a range that includes its own cell shows `#CYCLE!`.

### Audio
- [ ] Tap Audio, allow the microphone. A recording bar shows a live waveform and timer.
- [ ] Stop. An audio row appears: play, waveform, duration, "x".
- [ ] Play, pause and resume. The waveform fills and pulses while playing; the duration counts.
- [ ] Cancel a recording (the "x" in the bar). Nothing is added.
- [ ] Deny the microphone permission. A message with a "Settings" action appears.
- [ ] Tap the waveform: playback jumps there (and starts if it was idle). Drag across the waveform to scrub. A paused note stays paused after seeking.
- [ ] Tap the speed chip: 1x, 1.5x, 2x, back to 1x. Playback speed changes immediately while playing and applies to the next note you play.
- [ ] The "x" removes the audio and its file.

### Add bar, cards and checklist sort
- [ ] The add bar order is +, Text, List, Cards, Tag. The + chip opens Image, Camera, Audio, Link, Table and Divider; each adds its block and closes the row. Audio is hidden while recording.
- [ ] The add bar has a Cards chip instead of separate Prompt, Quote and Code chips. Tapping it opens a row with Prompt, Quote and Code; each adds its block and closes the row.
- [ ] While the +, List, Cards or Tag row is open, the text formatting row (H1, H2, H3, B, I, U) is hidden; it returns when the row closes. It is also hidden while recording audio.
- [ ] In a checklist with a mix of done and open items, the menu entry "Done items to the bottom" moves done items down, keeping the order inside each group. It is disabled when already sorted. Undo restores the order.

### Link and prompt
- [ ] Link block: enter a title and `example.com`. The open button works. `not a url` shows an error and disables open.
- [ ] Prompt: write text, tap copy, paste somewhere else. The text matches.

### Share into Stackpad, export all, automatic backup
- [ ] In a browser, share a page to Stackpad: a new note opens with the page title as its title and a link card. Share plain text from another app: the text is in a new note. Share one and several pictures from the gallery: they appear as images.
- [ ] Share while the app lock is on: the note opens after unlocking.
- [ ] Settings, **Export all notes as Markdown**: save the zip, unzip it. Each note is a `.md` file, folder notes are in folders, pictures show in a Markdown viewer, locked notes are missing and the message says how many were left out.
- [ ] Settings, **Back up automatically**: turning it on asks for a folder first. After picking, **Back up now** creates `stackpad-auto-<today>.zip` there and the status shows the time. Running it twice on one day leaves one file for that day.
- [ ] Switch Daily/Weekly; the choice stays after reopening. Switch the feature off: no new backups. After a few days the folder holds at most 7 automatic backups and other files in it are untouched.
- [ ] Delete the folder or revoke access, then Back up now: the status says the backup failed. Restore from an automatic backup using Restore backup.

### Version history and tile
- [ ] Open an existing note, type a few words, wait a moment, and open the 3-dot menu, Version history: it lists the earlier state (not the one on screen). A brand new note shows "No earlier versions yet".
- [ ] Open a version: its title and content preview show. "Restore this version" puts it into the note; the 3-dot menu, Version history now also lists the text you replaced; the top Undo brings it back too.
- [ ] Keep editing for 25+ minutes (or change the phone clock): new versions appear about every 10 minutes, and never more than 20 for one note. Changing only the color, pin or tags adds no version.
- [ ] A restored version with pictures shows its pictures. Delete the note forever: no errors, and the pictures are cleaned up.
- [ ] Update the app over a build from before 2.9.0: notes are all still there (no crash on start) and history starts empty.
- [ ] Pull down the Quick Settings panel, edit tiles, add "New note": tapping it opens Stackpad on a blank note (also with the phone locked behind the lock screen: it asks to unlock first).

### Appearance
- [ ] Theme menu: System, Light and Dark each apply immediately and persist after restarting the app.
- [ ] Spacing is compact; text is small but readable; layouts fit in portrait and landscape.
- [ ] TalkBack announces buttons with meaningful labels.

### Side menu (2.11.0)
- [ ] Tap the menu button: the menu slides in covering 80% of the width and the notes slide right (not covered); a strip of notes stays visible.
- [ ] Tap the visible notes: the menu closes and no note opens. Back and a left swipe also close it. A right swipe on the list opens it.
- [ ] Long-press a note (selection mode): swiping right does not open the menu.
- [ ] Home tab: All notes, Pinned and Trash show correct counts; the counts change when you pin, trash or restore a note.
- [ ] Home tab: All notes / Pinned show the right list and the top-bar title; Trash opens the trash.
- [ ] Moon button (bottom right of Home) opens System / Light / Dark and switches the theme; it is no longer in the top bar.
- [ ] Folders tab: No folder and each folder filter the list and close the menu; + creates a folder; rename and delete icons still show in the top bar for a selected folder.
- [ ] Tags tab: tapping a tag shows its notes and closes the menu; "Filter tags" narrows the list (clear button works); the sort button switches Name / Most notes; empty states read correctly.
- [ ] Settings gear in the header opens Settings. Rotate the phone: layout stays correct.

### Home look and motion (2.12.0)
- [ ] Home has no top bar: a rounded search bar with the menu icon inside; typing filters notes; the x clears it.
- [ ] PINNED and RECENT headers show; the layout and sort icons are on the first header and both work.
- [ ] List rows: time (today shows time of day), bold title, preview, tag chips, pin icon for pinned notes, accent bar for pinned/colored notes.
- [ ] Grid shows the same content as cards; switching list/grid fades smoothly.
- [ ] Three-dot menu on a note: Pin/Unpin, Move to folder, Add tag and Move to trash all work (trash offers Undo).
- [ ] Long-press selects notes; checkboxes replace the three-dot menus; selection actions still work.
- [ ] With no notes: tip chip, a tip, and "Create a new note" opens a new note. Close and reopen: the tip can change.
- [ ] Search with no result and a folder with no notes show a short message, not the tip.
- [ ] Folder view: top bar with Search, layout, sort and a three-dot menu (Rename, Delete); the Search icon shows/hides the search box. Tag view has no three-dot menu.
- [ ] Motion: menu slides smoothly and follows a drag; notes move/fade when pinned, trashed or re-sorted; screens slide and fade; the + button scales away in selection mode; Trash list animates.
- [ ] With Android "Remove animations" on, animations are skipped or very short.

### Titles, list cards, reminders (2.13.0)
- [ ] Create a note, leave the title empty, type some text, go back: the list shows "Note dd-mm-yyyy hh:mm AM/PM" for its creation time. Reopen it: that is the title and you can edit it. An empty new note is still discarded.
- [ ] Clear a note's title: it returns to the automatic title. Old untitled notes show it too.
- [ ] List layout: rounded cards with space between them, two preview lines at most, no pictures; more space under the title. Grid still shows formatted previews.
- [ ] Home search bar and menu button sit below the status bar; in selection mode the selection bar does too.
- [ ] Menu > Home > Reminders shows a count equal to the unchecked checklist items with a due date; the screen lists them earliest first, overdue in red; tapping opens the note; checking an item or removing its date removes it. Locked notes are left out.

### List styles and tags (2.14.0)
- [ ] Add bar > List: Bullets, Numbers and Checklist show; Bullets and Numbers have an arrow and open a style row above, in one horizontal scrolling row.
- [ ] Bullets styles: round, hollow, square. Numbers styles: 1. A. a. I. i. α. Picking one inserts a list with that marker; Enter adds items with the same style; long lists keep correct numbering (e.g. roman iv, ix).
- [ ] Tapping Bullets again (or switching rows) closes the style row; the text toolbar hides while option rows are open.
- [ ] Share/export a note with these lists: Markdown shows "-" for all bullet styles; PDF/text keep the markers. Old notes with bullets, numbers and letters look the same as before.
- [ ] The Tag button is gone from the add bar. Above the title there is always an "Add tag" chip: it opens a pop-up listing known tags (check mark on this note's tags), tapping toggles one; "New tag" opens the new-tag dialog; tag chips next to it still remove on tap.

### Fonts (2.15.0)
- [ ] All text (menus, buttons, chips, previews, note titles, headings, editor text) uses Plus Jakarta Sans (rounded geometric letters; italic text is a true italic, not slanted).
- [ ] Bold, semi-bold and medium weights all look different (no flat or missing weights); italic and bold-italic text still render.
- [ ] Code and prompt blocks are still monospace. Check light and dark themes and the largest Android font size for clipped text.
- [ ] Hindi/Arabic/CJK or emoji text still shows (the system font fills in what Plus Jakarta Sans lacks).

### Editor bars and lists (2.16.0)
- [ ] Selected chips and text buttons (bold, H1, ...) are clearly highlighted.
- [ ] List row: Bullets, Numbers, Letters, Checklist. Bullets: round, hollow, square (same size, centered on the line). Numbers: 1. I. i. Letters: a. A. α.
- [ ] Roman and Greek lists are not indented more than other lists; items line up with the text beside the marker.
- [ ] Add row: Image, Audio, Link, Table, Divider. Image opens Gallery and Photo above it, both work.

### Sort, group and pictures (2.17.0)
- [ ] The sort icon (Home header or folder/tag top bar) opens a sheet: Sort by (Date edited, Date created, Title) and Group by (Default, None, Abc, Year, Week, Month); the selected rows have a check. Changes apply at once.
- [ ] The direction button flips the order (New - old / Old - new; A - Z / Z - A for Title). Pinned notes stay on top; untitled notes stay last when sorting by title.
- [ ] Group by shows headers: Abc (letters, # for others), Year, Week (This week, Last week, Nov 9 – Nov 15), Month (November 2026). None shows one "All notes" header on Home. Close and reopen the app: the choice is kept.
- [ ] Crop a picture, then open the editor again: the full original picture is shown (not the cropped one); saving applies the new edit to the original. "Restore original" still works.
- [ ] More space between the "words · created" line and the first text of a note. The add bar shows Add, Text, List, Cards only.

### Adding a list (2.28.1)
- [ ] In a new empty note, tap List and choose a bullet: one bullet appears and the cursor is next to it, on the same line (no empty line below). Type a word, press Enter: a second bullet.
- [ ] Same for a numbered list, a tick-box list, and a quote (Add, Quote): the cursor is on the new line.
- [ ] In the middle of a paragraph, add a list: text before, the list line with the cursor, text after.
- [ ] At the very start of a note that has text, add a list: the list line comes first and the cursor is on it, not at the end of the text.

### Tick boxes and quotes inside the text (2.28.0)
- [ ] Open a note with a tick-box list (some ticked) and a quote: they look right (box in front, ticked ones filled with a check and struck through, quote in italics with a bar at the left).
- [ ] Tap the box of an item: it ticks; the text is struck through. Tap again: unticked. Tapping the text itself only places the cursor.
- [ ] Add a tick-box list from Add, Checklist, Checkbox list. Type an item, press Enter: a new empty (unticked) box appears. Enter on the empty box ends the list.
- [ ] Press Backspace at the start of a tick-box line: the box goes and the word stays; again: the word joins the line above. Tab / Indent moves a box one level in; a ticked box keeps its tick.
- [ ] Select text from a paragraph across a tick-box line and a quote line and delete, copy and paste: it works; the boxes and the quote bar come along when pasted.
- [ ] Type or paste a quote, make it two lines: one long bar. Enter on the empty quote line ends it.
- [ ] Bold, color and highlight some words in a tick-box line and in a quote: they show.
- [ ] Add a Task list (with a date): it is still its own block and its reminder still fires.
- [ ] Share as Markdown, plain text, PDF or image: tick boxes show as `- [x]` / `- [ ]` and quotes as quotes.
- [ ] Undo after ticking a box.

### Lists inside the text (2.27.0)
- [ ] Open a note that has a bullet list and a numbered list: they look as before (markers in front of the text, text indented, long items wrap under their own text, not under the marker).
- [ ] Tap at the end of a bullet item and press Enter: a new bullet appears below. Type a word. Press Enter on the empty bullet: the bullet disappears and the line becomes normal text, no extra line.
- [ ] In a numbered list press Enter twice at the end: the numbers go 1. 2. 3. and the third empty number disappears on the second Enter.
- [ ] Put the cursor at the very start of a bullet item that has a word and press Backspace: the bullet goes and the word stays on its line. Press Backspace again: the word joins the end of the line above.
- [ ] Hold Backspace at the end of the last item of a five-item list: it deletes letters, line breaks and the whole list without stopping.
- [ ] Select from the middle of a normal paragraph above a list to the middle of an item below it, and delete, copy and paste: it works across the lines.
- [ ] Nested item: press Tab (keyboard) or Indent in the List row: the item moves one level in (a. under 1., or a smaller bullet). Outdent moves it back. The first item cannot be indented. Backspace at the start of a nested item first moves it one level out.
- [ ] Bold a word in an item, make an item a heading (H2), change its color: the marker sits at the first row of the item and wrapped rows stay indented.
- [ ] Caret check: type at the end of an empty last bullet, and tap at the start, middle and end of items: the caret is on the right line each time, also on the empty last line.
- [ ] Add a bullet list from the List row in the middle of a paragraph, and a numbered list right after a bullet list: each is separate; numbers restart at 1.
- [ ] Paste `- one\n- two\n  - sub` from Markdown: lines with markers and the sub level.
- [ ] Share as Markdown, as plain text and as PDF/image: the lists look as before. The note card preview shows the list.
- [ ] Undo after Enter, after Backspace at the start and after Indent: each goes back one step.
- [ ] Tick-box lists and quotes still work as before.
- [ ] If you use the PC app: a note with lists opens there and shows the list text. Do not edit it there yet (the bullets would be lost).

### Groundwork, no visible change (2.26.2)
- [ ] Open a few old notes (text, lists, checklists, quotes, pictures): they look and edit exactly as before.
- [ ] Create a note with text and a list, close and reopen it: unchanged. Back up and restore: unchanged.
- [ ] If you use the PC app: a note saved by this version still opens and syncs there.

### Heading spacing and deleting in lists (2.26.1)
- [ ] Type a few normal lines, then an H1 line, an H2 line and an H3 line, one Enter each: the lines are spaced by their own text height (no empty-looking line above, below or between headings). Compare with the normal lines above: the gap before and after a heading is about one heading line, not two.
- [ ] A long heading that wraps to two lines: the two lines sit close together, like a wrapped paragraph.
- [ ] Turn a heading back to normal text (tap H1 again): the spacing returns to the normal line height.
- [ ] A bullet item that is a heading (paste `- ## Title`): bigger, with its bullet on the first line, and no extra space around it.
- [ ] Make a list of five items with a few letters each, put the caret at the end of the last one and hold Backspace: it deletes the letters, then the empty item, then the letters of the item above, and so on, without letting go. A sub-item first moves out one level, then goes on the same way. The last item left empty removes the list.
- [ ] Tick state and level of the item above are kept when you delete an empty item below it (checkbox list: a ticked item above stays ticked).

### Formatting in list items (2.26.0)
- [ ] Paste `- ## Title\n- plain\n- **bold** and *italic*` into a text block: a bullet list whose first item is shown as a heading (bigger, the bullet on its first line), the second plain, the third with bold and italic.
- [ ] Same with `1. # Big`, `- ###### Small` (shows as H3) and a nested `    - ## Sub`.
- [ ] Type at the start, middle and end of a heading item: the heading stays on the same letters; delete part of it and the rest stays a heading.
- [ ] Press Enter in the middle of a heading item: both halves are headings. Press Backspace at the start of a heading item: it leaves the list as a heading paragraph.
- [ ] Copy the list (select the block, Copy) and paste: the headings come back. Share as Markdown: the items read `- ## Title` and open the same way when imported again.
- [ ] Back up and restore, or sync with the PC app and back: the item formatting is still there. On the PC, editing the text of a formatted item keeps the formatting on the letters that did not change.
- [ ] Old notes with lists open and look the same.

### Markdown spacing and copying blocks (2.25.0)
- [ ] Paste `One\n\nTwo\nThree` into a text block: you get "One", an empty line, then "Two" and "Three" on the next line (no empty line between those two).
- [ ] Paste `# Title\n\nBody\n\n- a\n- b\n\nEnd`: the heading and Body sit on consecutive lines (no empty line), the list is a list, and End follows it with no empty line.
- [ ] Open a `.md` file with blank lines between paragraphs: the spacing matches the file.
- [ ] Share a note as Markdown: lines of one paragraph end with two spaces and an empty line in the note is a blank line. Import that file again: the text looks the same as before (no extra empty lines).
- [ ] Select several blocks (a text block with a colored and highlighted word, a bullet list with a sub-item, a checklist with a due date), tap Copy, then paste into an empty text block (also in another note): the blocks come back with the same colors, highlight, levels and due date.
- [ ] Copy blocks that include a picture or a recording and paste: you get Markdown (the picture is a placeholder), nothing breaks.
- [ ] Copy text from another app (such as a chat answer in Markdown) and paste: it still becomes blocks as before.

### List backspace and pinned icon (2.24.1)
- [ ] Bullet list with three items: put the caret at the very start of the middle item (it has text) and press Backspace. The item becomes a paragraph with the same text, the caret stays in front of it, the first item is still a list and the third item is a new list.
- [ ] Same on the first item (no list above) and on the last item (no list below). A one-item list becomes a plain paragraph.
- [ ] Numbered list: the items after the cut start again at 1. A sub-item at the start still moves out one level first; an empty item is still removed by Backspace.
- [ ] Undo brings the list back in one step.
- [ ] Pin a note: the pin in the editor's top bar is filled and in the accent color; the note's card in the list shows a filled pin. Unpin: both are outlined again.
- [ ] Select two pinned notes: the selection bar shows a filled pin; select one pinned and one unpinned: outlined.

### Back, folders and tags (2.24.0)
- [ ] Open a folder, press Back: the list shows All notes (the app stays open). Same from a tag, Pinned and a color filter. Press Back on All notes: "Press back again to exit" appears and the app stays; a second Back within two seconds leaves the app, and waiting longer shows the message again.
- [ ] Open search, type something, press Back: the text clears and search closes. With the side menu open, Back closes the menu first; in selection mode Back ends the selection first.
- [ ] Open a folder and tap the three dots in the top bar: Rename folder and Delete folder open right under the icon, and both work.
- [ ] Long-press a folder in the side menu (Folders tab): a small menu with Rename folder and Delete folder opens next to it, with a short vibration. A normal tap still opens the folder. "No folder" has no long-press menu.
- [ ] Long-press a tag (Tags tab): Rename tag and Delete tag. Rename: every note with the tag shows the new name (also archived and trashed ones). Rename to a tag that exists: the notes end up with one copy of it. While the list is filtered by the tag, the filter follows the new name.
- [ ] Delete tag: the dialog says the notes are kept; afterwards no note has the tag and the list is not left empty by an old filter.

### Text color, line height and hex colors (2.24.0)
- [ ] Format row: the Color chip sits between Size and Highlight. Select some letters, choose Red: they turn red (lighter red in the dark theme). Default removes it. With only the caret placed, the next typed letters get the color.
- [ ] A selection with two colors shows no tick in the Color menu. Color and Highlight can be used together on the same letters.
- [ ] Line height options read Small, Normal, Large and Huge; an older note with Relaxed lines now shows Large ticked and looks the same.
- [ ] Type `#FF5733`: it is shown on an orange background. `#0af`, `#fff` and `#000` too. `#1A237E` (dark) has white letters, `#FFE066` (light) has black letters, in both themes.
- [ ] `#123`, `#404`, `#hashtag`, `#ff57` and `a#fff` are left plain. Editing the hex digits updates the color at once; Undo and copy/paste give the same plain text.
- [ ] A hex color inside a list item is shown too.

### Editor and Markdown (2.23.0)
- [ ] Type a very long note title: it wraps onto more lines and the last words stay visible. Enter/Next moves to the text.
- [ ] Lists have no X. Backspace on the last empty item removes the list.
- [ ] Tap an item in a list: indent and outdent arrows appear at its end (disabled when not allowed: the first item cannot be indented, an item goes at most one level under the one above). Indent a middle item that has sub-items: they move with it. Four levels at most. Numbers restart under each parent (1. 2. then 1. 2.). Enter on a sub-item makes another at the same level. Backspace at the start of a sub-item outdents it. Works in bullets, numbers, letters and checkbox lists; the task checklist card has no indent.
- [ ] Share > PDF/Image and the Home preview show the indentation; Share as Markdown and text show it with spaces.
- [ ] Text row: Strikethrough works on selected text and as a typing style, like bold. Share as Markdown writes `~~text~~`; importing that Markdown file brings the strikethrough back.
- [ ] Put a card (table) with a text line below it. Tap the small space under the card: the cursor is at the start of that text line, not at its end.
- [ ] Add a link card with the address of a web page (https): after a moment its picture appears above the title and the empty title fills in. Add a link to a direct image address (.jpg/.png): the picture shows. Turn on airplane mode, add another link: nothing breaks and the preview appears the next time you open the note online. Change the address: the old picture goes and a new one loads. Back up and restore: the preview picture is still there offline. Remove a link card: the picture is cleaned up.
- [ ] Link card preview: use a news/blog article address and a direct `.jpg` address; the picture shows above the title in both. If a site shows no picture, tap the Reload preview arrow once (online). Some sites (for example ones behind a login or that block apps) simply have no preview.
- [ ] Link cards: a Wikimedia picture address (`https://commons.wikimedia.org/wiki/Special:FilePath/Wood-stains.jpg`) shows its picture; a page without a picture shows "No picture found on this page" under the address; the Reload arrow tries again.
- [ ] The Reload arrow on a link card spins while the preview loads and stops when it is done (also when offline). A page with no picture (for example the Wikipedia article for Markdown) shows its small icon, site name and description above the title; tapping that area opens the link. Reload works again after going online.
- [ ] A web address typed or imported into a list item is colored and opens the browser when tapped; the rest of the item still edits normally.
- [ ] Math chip (next to Cards): greyed out with no cursor or in a card/table. The row shows Xⁿ, Xₙ and the groups Operators, Compare, Greek, Calculus, Sets and logic, Arrows, Special. Tap a group: its symbols open in a row above; tap it again to close. Tapping a symbol types it at the cursor (over a selection it replaces it), the keyboard stays, undo removes it.
- [ ] Xⁿ: tap it with only the cursor placed (button highlighted), type 2, +, n: they come out ²⁺ⁿ; tap again (or Xₙ, which switches) to stop. Xₙ: type 1 2: ₁₂. Select "12" and tap Xⁿ: it becomes ¹². Closing the Math row or tapping another block turns the mode off. Capital letters stay normal.
- [ ] Type or paste `github.com/user/repo`, `www.example.com` and `https://example.com/a` in a text block: all three are colored as links and open the browser when tapped. `notes.txt`, `node.js` and `name@gmail.com` are not links.
- [ ] From a file manager open a `.md` file with Stackpad (Open with): a new note opens with the title, bold/italic/strikethrough, headings, nested lists, tables and quotes. Same for a `.txt` file. A file larger than 2 MB shows a message and saves nothing. Opening the same file twice makes two notes.
- [ ] Paste text from an AI chat that has `$E = mc^2$`, `$$\frac{a}{b}$$`, `\(\alpha \leq \beta\)` into a text block: it turns into `E = mc²`, `a/b`, `α ≤ β`. Typing a `$` by hand changes nothing. "It costs $5 and $6" stays as it is. Share the same text into Stackpad: converted too.
- [ ] Markdown share/export of a note with bold, italic, underline, strikethrough, a heading, `5 * 3` and `snake_case`: opens in another Markdown reader with the same formatting, and importing it back keeps the text and styles.

### Changes list (2.22.0)
- [ ] The editor's 3-dot sheet and the Home note ⋮ sheet open fully expanded. Home sheet: Pin, Archive, Duplicate, Add to home, Move to folder, Move to trash, Add tag (toggle, New tag) and Add color all work; the note updates behind the sheet. Folder, tag and search lists use the same sheet.
- [ ] There is no Templates or Save template anywhere (editor sheet, README, menus).
- [ ] Nothing is red: buttons, icons, links and the cursor are navy (light) or near-white (dark). Selected chips, toolbar buttons, menu rows, selected blocks and selected notes all use the same soft pink pill.
- [ ] Quote is cream, Prompt lavender with a purple label, Code dark navy with a green label and light text, in light and dark themes; copy and close buttons are visible on each.
- [ ] While typing, no H1/H2/H3/bold row is shown. Tap Text: the chip is highlighted and its row opens (H1, H2, H3, bold, italic, underline); tap Text again: the row hides. The buttons format the focused text. Opening another chip closes this row. With no text block tapped yet it says "Tap a text block to use the text options."
- [ ] Put a table (or checklist) in the middle of a note, with a card after it. Tap the thin space just below the table: a blank text block appears there with the cursor in it; tap the space below it again: no second block is added. Tap the space below a card that is followed by text: the cursor goes into that text. Tap the empty space under the last block: the cursor goes to the end of the note. None of these happen while selecting blocks.
- [ ] Format chip sits between Text and List. Select some letters in a text block: Font and Highlight change only those letters (a line can mix fonts and colors); the menu shows a check on what the selection has (no check when it is mixed). With only the cursor placed, pick Font or Highlight and type: the new letters get it. Pick Default / None on selected letters: they go back to normal. Line height changes every line the selection touches (the cursor line when nothing is selected) and the lines keep it when you type; Size changes the whole block. Reopen the note: everything is kept. Headings keep their size.
- [ ] Put the cursor in a table cell, a checklist, a quote/prompt/code card, or leave no cursor: the Text and Format chips are greyed out and do nothing. Open Format in a text block, then tap into a card: the row closes and the chip is greyed.
- [ ] Selected items (menu rows, chips, toolbar buttons, selected blocks and notes) are light purple, not pink, in light and dark. Icons and note text look a little thicker than in the first 2.22.0 build.
- [ ] No card has a colored bar on its left edge: Quote blocks (editor, note previews in Home, exports are unchanged), and notes in the list, pinned or colored. A colored note is still tinted and a pinned note still shows its pin.
- [ ] Undo/redo still works after a Format change.

### New look (2.21.0)
- [ ] Light theme: warm off-white background, navy text, coral accent (selected menu row, switches, buttons). Dark theme: deep navy background, the same hues lighter.
- [ ] Every icon is a thin rounded line icon (menu, search, add, close, back, pin, tag, folder, trash, archive, lock, undo/redo, the editor toolbars, settings). None is missing, blank or cut off; the Add block and format toolbars still highlight the active item.
- [ ] Note colors (pick one in the note options) tint cards in both themes and are readable; existing colored notes keep their color.
- [ ] Bold, italic, underline in the editor and the format toolbar still work; italic text looks like a true italic.
- [ ] The window background matches the theme (no white flash in dark mode) and the widget uses the new colors.
- [ ] The layout of every screen is unchanged.

### Note options sheet (2.20.0)
- [ ] In a note, the 3-dot button opens a bottom sheet: title, tags, Created at, Last edited at (format 23-11-2026 06:29 PM), Add tag and Add color chips, then the action grid. Swipe down or tap outside closes it.
- [ ] Add tag opens the tag list (tap to add or remove, New tag creates one). Add color shows the color swatches; picking one colors the note and the 3-dot icon is tinted.
- [ ] Pin / Unpin toggles the pin (the label changes). Lock / Unlock asks for the screen lock and works as before.
- [ ] Archive: the note closes and leaves the Home list. Side menu, Home tab: **Archive** shows the count; the note is there. Tap it to open; the sheet says Unarchive. The unarchive button on the Archive screen puts it back in the list.
- [ ] Archived notes do not show in search, the tag counts or the widget's latest note; they are still in a backup and in a restore.
- [ ] History opens the version list. Copy copies the text ("Note copied"); Share opens the share sheet with plain text; Export opens a page with Text, Markdown, Image, PDF and Share options, and Back returns.
- [ ] Duplicate: "Note duplicated"; a copy titled "... (copy)" appears in the list, not pinned, with the same content and pictures. Duplicate a blank new note: "Nothing to duplicate yet". Erase the original from the trash: the copy still shows its pictures.
- [ ] Add to home: the launcher asks to add a shortcut; tapping it opens that note. On a launcher without support the tile is not shown.
- [ ] Select blocks and Move to trash work as before (trash asks to confirm).
- [ ] Update from 2.19.0 keeps all notes; none are archived.

### Table handles (2.19.0)
- [ ] The header no longer has + Row, - Row, + Col, - Col. Tap a top-row cell: a small rounded handle appears on the right border of that column, centered in the row. It does not move or wrap the text. Tap a cell that is neither in the top row nor the left column: no handle.
- [ ] Tap a left-most cell: a handle appears centered on the bottom border of that row. Cell A1 shows both handles.
- [ ] Column handle menu: insert left, insert right, move left, move right, clear column, delete column. Each works; move left is disabled on the first column, move right on the last, delete when only one column is left, inserts at 12 columns.
- [ ] Row handle menu: same with above/below/up/down; limits at 1 and 50 rows.
- [ ] The handle stays while its menu is open, and disappears after choosing or dismissing when no cell is being edited.
- [ ] Formulas: put 1 in A1, 2 in A2 and =A1+A2 in B1. Insert a row above row 1: the formula becomes =A2+A3 and still shows 3. Delete row 2 (the old A1): the formula shows #REF!.
- [ ] Drag the column handle sideways: the column resizes live and stops at a minimum and maximum width; drag the row handle up and down for the row height. Reopen the note: sizes are kept.
- [ ] Undo after a resize or a menu action restores it in one step.
- [ ] Import a CSV: sizes reset. Export CSV still works. A table from an older version opens with default sizes.

### Checkbox list and Task list (2.18.0)
- [ ] List row: Bullets, Numbers, Letters, Checklist. Checklist (with an arrow) opens a row above with Checkbox list and Task list.
- [ ] Checkbox list: Enter adds a new unchecked item; tapping a box checks it and strikes the text; tapping again unchecks it; Backspace on an empty item removes it (the last one removes the list); the list survives closing and reopening the note.
- [ ] Task list: works as before (due dates, reminders, progress, menu) and is named "Task list" in the hint, menus and Reminders screen. Old notes' checklists load unchanged.
- [ ] Export or share a note with a checkbox list: Markdown shows `- [ ] item` / `- [x] item`; PDF/Word/text show `[ ]` / `[x]`.

- [ ] Selection mode: the select-all button turns into a checked box when everything is selected and tapping it again deselects all; there is no range button. The title shows just the number. Delete removes the selected blocks and the note's Undo button brings them back. The three-dot menu: Move to new note (blocks leave this note, a message shows, the new note is in Home with them), Copy to new note (blocks stay), Delete. Pictures, audio and files in sent blocks are still there in the new note.
- [ ] Copy in selection mode, then paste into a text block of a note: lists, checklists, quotes, headings and bold/italic come back as real blocks, not Markdown symbols. Pasted into another app it reads as Markdown.
- [ ] Home: three dots on a note > Copy copies its text, Share opens the share sheet, Export offers Text, Markdown, Image, PDF and options; each works like inside the note. Selection-mode three-dot menu opens directly below the button and has only Move to new note and Copy to new note.
- [ ] Image export of a very long note (for example 150+ blocks or several tall pictures): several PNGs named note-1, note-2 and so on are saved to the gallery and the share sheet offers all of them; they join without a gap or a cut line, and no cut goes through a line of text when a gap between blocks was available. A short note still gives one picture. Options (theme, tint, text size, pictures, hide completed, clean-up) apply to every piece.
- [ ] Export a note as image and PDF next to the editor: the page color and text look like the editor; the quote card is cream with a thin outline and no colored bar; code is dark navy with light text; prompts are lavender; link cards show their picture (and hide it when Include pictures is off); the title has room below it and the date line has room before the first block. Check light, dark and match-app themes.
- [ ] Headings: in a text block with Heading 1, 2 and 3 lines, the lines do not overlap and the caret sits on the line you tapped (not on the line above), at every text size (Small, Medium, Large). Typing, selecting and the handle behave the same in heading lines as in body lines.
- [ ] New logo: the launcher icon shows the S of blocks on a sand background in square, round and themed (monochrome) shapes without clipping; the reminder notification's small icon is the S in one color; the widget and the side menu show the same logo.

## Windows release files (after pushing a `desktop-v` tag)

- [ ] The Download APK button still opens the Android release (the desktop release is not marked Latest).
- [ ] The `Desktop release` workflow finishes green and the release lists `...-windows-setup.exe` and `...-windows-portable.exe`.
- [ ] The portable exe opens the Stackpad window without a console window.
- [ ] The installer installs (no admin needed), adds a Start-menu entry, launches the app, and uninstalls cleanly.
- [ ] Windows SmartScreen may warn because the files are unsigned; "Run anyway" works.

## PC app theme and Settings

- [ ] With Windows in dark mode and in light mode, the whole window (sidebar, note list, editor, buttons, text fields) uses one theme, with readable text everywhere.
- [ ] Settings opens from the sidebar and closes with the same button; opening a note, a tab, New note or Sync with phone leaves Settings.
- [ ] Light and Dark switch immediately and are still chosen after restarting the app.
- [ ] Saving a computer name shows "Name saved"; after a restart the phone shows the new name. An empty name goes back to the computer's own name.
- [ ] Open data folder opens the folder that holds the notes.

## PC note menu and icon

- [ ] An open note shows the menu panel on the right: title, Created at, Last edited at, Tags, Folder, then Pin, Archive and Move to trash.
- [ ] Pin/Unpin, Archive/Unarchive and Move to trash work and the note list updates; in the Trash tab the panel shows Restore and Delete forever (second click confirms).
- [ ] Tags saved with Enter and the folder choice stick after reopening the note.
- [ ] stackpad.exe, the window, the taskbar, the installer and its Start-menu shortcut show the Stackpad logo.

## PC navigation

- [ ] The left column shows the logo, "Stackpad", the Settings gear, All notes, Pinned, Archive and Trash with correct counts, and the bottom bar (Home, Folders, Tags, moon/sun).
- [ ] Each item opens the right list; the list column title matches; the active item is highlighted.
- [ ] Folders: choosing a folder (or "No folder") filters the list; adding a folder from there works.
- [ ] Tags: lists tags with counts; choosing one filters the list; All notes clears the filter.
- [ ] The moon/sun button switches Light and Dark and is remembered; the gear opens and closes Settings.
- [ ] Sync with phone is reachable from Settings.

## PC note menu actions, folders and undo

- [ ] Color: choosing a color shows a colored bar on the note in the list and the same color on the phone after a sync; the empty circle removes it.
- [ ] History: lists earlier versions newest first; Restore brings back that text, and the text from before is in the list afterwards; Back to note returns.
- [ ] Copy: paste in another app gives the note as Markdown. Export (.md) and Export text write files under `exports` in the data folder and show the path; exporting twice does not overwrite.
- [ ] Duplicate opens a copy named "<title> (copy)" that is not pinned, archived or locked; the original is unchanged.
- [ ] Locked note: Copy, Export, History and Duplicate are hidden and a notice is shown.
- [ ] Folders tab: select a folder, Rename it (list re-sorts, still selected), Delete folder (second click confirms); its notes stay without a folder, and the phone gets the change after a sync.
- [ ] Undo/Redo: typing then Undo removes the last second of typing; deleting a block can be undone and redone; both buttons are dimmed when nothing is left; opening another note resets them.

## PC list and editor layout

- [ ] "+ New note" sits above All notes in the navigation and opens a new note.
- [ ] With no notes at all the area shows the welcome and an Add note button that opens a new note; empty Archive, Trash or a search show a short "No notes" text instead.
- [ ] Notes appear as two columns of cards with date, title, preview, tags, a pin for pinned notes and a tint for colored notes; clicking a card opens it.
- [ ] The editor fills the area, ← Back returns to the list (changes saved, list updated), and blocks have no Up/Down buttons.
- [ ] Search sits above the cards and filters them; the status line stays at the bottom.
