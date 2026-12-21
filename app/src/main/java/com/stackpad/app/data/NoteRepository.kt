package com.stackpad.app.data

import com.stackpad.app.data.backup.BackupFile
import com.stackpad.app.data.backup.BackupFolder
import com.stackpad.app.data.backup.BackupNote
import com.stackpad.app.data.backup.RestoreSummary
import com.stackpad.app.data.db.FolderDao
import com.stackpad.app.data.db.FolderEntity
import com.stackpad.app.data.db.NoteDao
import com.stackpad.app.data.db.NoteEntity
import com.stackpad.app.data.db.NoteVersionDao
import com.stackpad.app.data.db.NoteVersionEntity
import com.stackpad.app.data.db.TombstoneDao
import com.stackpad.app.data.db.TombstoneEntity
import com.stackpad.app.domain.sync.SyncEntry
import com.stackpad.app.domain.sync.TombstoneKind
import com.stackpad.app.domain.sync.TombstonePolicy
import com.stackpad.app.data.model.Block
import com.stackpad.app.data.model.NoteVersion
import com.stackpad.app.data.model.isBlank
import com.stackpad.app.domain.history.HistoryPolicy
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.model.BlockFactory
import com.stackpad.app.data.model.Folder
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.model.NoteSummary
import com.stackpad.app.data.model.mediaFileNames
import com.stackpad.app.domain.backup.BackupRules
import com.stackpad.app.domain.backup.MergeDecision
import com.stackpad.app.domain.notes.FolderNames
import com.stackpad.app.domain.search.SearchQuery
import com.stackpad.app.domain.notes.TagCount
import com.stackpad.app.domain.notes.Tags
import com.stackpad.app.domain.notes.TrashPolicy
import com.stackpad.app.domain.notes.AutoTitle
import com.stackpad.app.domain.notes.DuplicateTitle
import com.stackpad.app.domain.reminders.ReminderEntry
import com.stackpad.app.domain.reminders.ReminderList
import com.stackpad.app.domain.reminders.ReminderPlanner
import com.stackpad.app.domain.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/** Single entry point for reading and writing notes, folders and their media files. */
class NoteRepository(
    private val dao: NoteDao,
    private val folderDao: FolderDao,
    private val versionDao: NoteVersionDao,
    private val tombstoneDao: TombstoneDao,
    private val media: MediaStorage,
    private val reminders: ReminderScheduler,
    private val scope: CoroutineScope,
) {
    private val writeLock = Mutex()

    private companion object {
        /** Fresh files may belong to a note that is still being edited, so they are never swept. */
        const val ORPHAN_MIN_AGE_MS = 10 * 60 * 1000L

        /** SQLite allows only so many variables per statement, so id lists are split. */
        const val SQL_CHUNK = 500
    }

    // region Reading

    /** Notes outside the trash that match [query]. Filtering and sorting happen in the caller. */
    fun observeSummaries(query: String): Flow<List<NoteSummary>> {
        val words = SearchQuery.words(query)
        return dao.observeActive("").map { list ->
            if (words.isEmpty()) {
                list.map { it.toSummary() }
            } else {
                // Every word must match somewhere; the preview becomes a snippet around the first hit.
                list
                    .filter { SearchQuery.matches(words, it.title, it.searchText, Tags.parse(it.tags)) }
                    .map { it.toSummary().copy(preview = SearchQuery.snippet(it.searchText, words)) }
            }
        }
    }

    fun observeTrashed(): Flow<List<NoteSummary>> =
        dao.observeTrashed().map { list -> list.map { it.toSummary() } }

    /** Notes in the archive (not in the trash), most recently edited first. */
    fun observeArchived(): Flow<List<NoteSummary>> =
        dao.observeArchived().map { list -> list.map { it.toSummary() } }

    fun observeFolders(): Flow<List<Folder>> =
        folderDao.observeAll().map { list -> list.map { it.toFolder() } }

    /** Every tag in use (outside the trash) with its note count. */
    fun observeTagCounts(): Flow<List<TagCount>> =
        dao.observeTagStrings().map { rows -> Tags.count(rows.map(Tags::parse)) }

    suspend fun load(id: String): Note? = dao.get(id)?.toNote()

    /** Pending checklist reminders across all notes outside the trash (locked notes are left out). */
    fun observeReminders(): Flow<List<ReminderEntry>> =
        observeSummaries("").map { notes ->
            ReminderList.sorted(
                notes.filter { !it.locked && it.blocksJson.isNotBlank() }.flatMap {
                    ReminderList.entriesOf(it.id, AutoTitle.orDefault(it.title, it.createdAt), BlockJsonCodec.decode(it.blocksJson))
                },
            )
        }.flowOn(Dispatchers.Default)

    /** The most recently edited note outside the trash. Waits for pending saves so it is current. */
    suspend fun latestSummary(): NoteSummary? = writeLock.withLock { dao.latestActive()?.toSummary() }

    // endregion

    // region Writing notes

    suspend fun save(draft: Note) {
        // A note without a title is named after the moment it was created.
        val note = draft.copy(title = AutoTitle.orDefault(draft.title, draft.createdAt))
        writeLock.withLock {
            val previousEntity = dao.get(note.id)
            val previous = previousEntity?.toNote()
            if (previousEntity != null) captureVersion(previousEntity, note.title, note.blocks, force = false)
            dao.upsert(note.toEntity(updatedAt = System.currentTimeMillis()))
            tombstoneDao.clear(TombstoneKind.NOTE.wire, note.id)
            val changes = ReminderPlanner.reconcile(previous, note, System.currentTimeMillis(), ZoneId.systemDefault())
            changes.cancel.forEach(reminders::cancel)
            changes.schedule.forEach(reminders::schedule)
        }
    }

    // region History

    /** Keeps [previous] as a version when [HistoryPolicy] says so (or always with [force], unless nothing changed). */
    private suspend fun captureVersion(previous: NoteEntity, newTitle: String, newBlocks: List<Block>, force: Boolean) {
        val oldBlocks = BlockJsonCodec.decode(previous.blocksJson)
        val blank = previous.title.isBlank() && oldBlocks.all { it.isBlank() }
        val changed = previous.title != newTitle || oldBlocks != newBlocks
        val now = System.currentTimeMillis()
        val existing = versionDao.forNote(previous.id)
        val latest = existing.firstOrNull()
        val take = if (force) {
            !blank && (latest == null || latest.title != previous.title || latest.blocksJson != previous.blocksJson)
        } else {
            HistoryPolicy.shouldCapture(latest?.capturedAt, now, changed, blank)
        }
        if (!take) return
        versionDao.insert(
            NoteVersionEntity(
                noteId = previous.id,
                savedAt = previous.updatedAt,
                capturedAt = now,
                title = previous.title,
                blocksJson = previous.blocksJson,
            ),
        )
        versionDao.delete(HistoryPolicy.idsToTrim(versionDao.forNote(previous.id).map { it.id }))
    }

    /** Earlier versions of the note, newest first. */
    suspend fun versions(noteId: String): List<NoteVersion> = versionDao.forNote(noteId).map {
        NoteVersion(it.id, it.savedAt, it.title, BlockJsonCodec.decode(it.blocksJson))
    }

    /** Keeps the saved state of the note as a version right now (before a restore), unless it is already the newest one. */
    suspend fun keepVersionNow(noteId: String) {
        writeLock.withLock { dao.get(noteId)?.let { captureVersion(it, "\u0000", emptyList(), force = true) } }
    }

    // endregion

    /** Saves on the app-wide scope so the write survives the caller being destroyed. */
    fun saveAsync(note: Note) {
        scope.launch { save(note) }
    }

    suspend fun setColor(id: String, color: Int) {
        writeLock.withLock { dao.setColor(id, color, System.currentTimeMillis()) }
    }

    /** Removes [tag] from one note. */
    suspend fun removeTag(id: String, tag: String) {
        writeLock.withLock {
            val entity = dao.get(id) ?: return@withLock
            val current = Tags.parse(entity.tags)
            val updated = current.filterNot { it == tag }
            if (updated != current) dao.setTags(id, Tags.serialize(updated), System.currentTimeMillis())
        }
    }

    suspend fun setArchived(id: String, archived: Boolean) {
        writeLock.withLock { dao.setArchived(id, archived, System.currentTimeMillis()) }
    }

    /** Saves a copy of the note (new id, titled "... (copy)", not pinned or archived). Returns its id, or null if the note is gone. */
    suspend fun duplicate(id: String): String? = writeLock.withLock {
        val source = dao.get(id)?.toNote() ?: return@withLock null
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = BlockFactory.newId(),
            title = DuplicateTitle.of(source.title, now),
            pinned = false,
            archived = false,
            trashedAt = null,
            createdAt = now,
        )
        dao.upsert(copy.toEntity(updatedAt = now))
        tombstoneDao.clear(TombstoneKind.NOTE.wire, copy.id)
        scheduleReminders(copy)
        copy.id
    }

    suspend fun setPinned(id: String, pinned: Boolean) {
        writeLock.withLock { dao.setPinned(id, pinned, System.currentTimeMillis()) }
    }

    /** Pins or unpins several notes at once. */
    suspend fun setPinned(ids: Collection<String>, pinned: Boolean) {
        writeLock.withLock { val now = System.currentTimeMillis(); ids.chunked(SQL_CHUNK).forEach { dao.setPinnedIn(it, pinned, now) } }
    }

    /** Files several notes in [folderId] (null = no folder). This counts as an edit (so sync sees it). */
    suspend fun setFolder(ids: Collection<String>, folderId: String?) {
        writeLock.withLock { val now = System.currentTimeMillis(); ids.chunked(SQL_CHUNK).forEach { dao.setFolderIn(it, folderId, now) } }
    }

    /** Adds a tag to several notes (ignored where it is invalid, a duplicate, or the note has too many). */
    suspend fun addTag(ids: Collection<String>, rawTag: String) {
        writeLock.withLock {
            ids.forEach { id ->
                val entity = dao.get(id) ?: return@forEach
                val current = Tags.parse(entity.tags)
                val updated = Tags.add(current, rawTag)
                if (updated != current) dao.setTags(id, Tags.serialize(updated), System.currentTimeMillis())
            }
        }
    }

    /**
     * Renames [tag] on every note that has it (archived and trashed ones too), so the tag stays one tag.
     * If a note already has [rawNew], the two merge. Invalid or unchanged names do nothing.
     */
    suspend fun renameTag(tag: String, rawNew: String) {
        val new = Tags.normalize(rawNew) ?: return
        if (new == tag) return
        rewriteTags { Tags.rename(it, tag, new) }
    }

    /** Removes [tag] from every note that has it. The notes themselves stay. */
    suspend fun deleteTag(tag: String) {
        rewriteTags { Tags.remove(it, tag) }
    }

    private suspend fun rewriteTags(change: (List<String>) -> List<String>) {
        writeLock.withLock {
            val now = System.currentTimeMillis()
            dao.idsAndTags().forEach { row ->
                val current = Tags.parse(row.tags)
                val updated = change(current)
                if (updated != current) dao.setTags(row.id, Tags.serialize(updated), now)
            }
        }
    }

    /** Moves several notes to the trash. */
    suspend fun moveToTrash(ids: Collection<String>) {
        ids.forEach { moveToTrash(it) }
    }

    /** Restores several notes from the trash. */
    suspend fun restore(ids: Collection<String>) {
        ids.forEach { restore(it) }
    }

    // endregion

    // region Trash

    /** Saves [note] (latest edits included) and moves it to the trash. Its media is kept. */
    suspend fun saveAndTrash(note: Note) {
        writeLock.withLock {
            val now = System.currentTimeMillis()
            dao.upsert(note.copy(trashedAt = now).toEntity(updatedAt = now))
            tombstoneDao.clear(TombstoneKind.NOTE.wire, note.id)
            ReminderPlanner.dueKeys(note).forEach(reminders::cancel)
        }
    }

    suspend fun moveToTrash(id: String) {
        writeLock.withLock {
            System.currentTimeMillis().let { dao.setTrashedAt(id, it, it) }
            dao.get(id)?.toNote()?.let { ReminderPlanner.dueKeys(it).forEach(reminders::cancel) }
        }
    }

    suspend fun restore(id: String) {
        writeLock.withLock {
            dao.setTrashedAt(id, null, System.currentTimeMillis())
            dao.get(id)?.toNote()?.let(::scheduleReminders)
        }
    }

    /** Re-creates every pending reminder, e.g. after a reboot or an app update cleared the alarms. */
    suspend fun rescheduleAllReminders() {
        writeLock.withLock { dao.allActive().forEach { scheduleReminders(it.toNote()) } }
    }

    private fun scheduleReminders(note: Note) {
        ReminderPlanner.plan(note, System.currentTimeMillis(), ZoneId.systemDefault()).forEach(reminders::schedule)
    }

    /** Permanently deletes the note and every image/audio file it owns. */
    suspend fun deleteForever(id: String) {
        writeLock.withLock { deleteNotes(listOfNotNull(dao.get(id))) }
    }

    suspend fun emptyTrash() {
        writeLock.withLock { deleteNotes(dao.allTrashed()) }
    }

    /** Erases notes that have been in the trash longer than the retention period. */
    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()) {
        writeLock.withLock {
            deleteNotes(dao.trashedAtOrBefore(TrashPolicy.cutoff(now)))
            tombstoneDao.deleteOlderThan(TombstonePolicy.cutoff(now))
        }
    }

    private suspend fun deleteNotes(notes: List<NoteEntity>, deletedAt: Long = System.currentTimeMillis()) {
        val candidates = HashSet<String>()
        notes.forEach { entity ->
            val note = entity.toNote()
            ReminderPlanner.dueKeys(note).forEach(reminders::cancel)
            candidates += note.blocks.flatMap { it.mediaFileNames() }
            candidates += versionDao.forNote(entity.id)
                .flatMap { BlockJsonCodec.decode(it.blocksJson) }
                .flatMap { it.mediaFileNames() }
            versionDao.deleteForNote(entity.id)
            dao.delete(entity.id)
            tombstoneDao.upsert(TombstoneEntity(TombstoneKind.NOTE.wire, entity.id, deletedAt))
        }
        // A duplicated note shares its pictures and recordings with the original, so only files nothing else uses are removed.
        val stillUsed = (dao.allBlocksJson() + versionDao.allBlocksJson())
            .flatMap { BlockJsonCodec.decode(it) }
            .flatMap { it.mediaFileNames() }
            .toSet()
        candidates.filterNot { it in stillUsed }.forEach(media::delete)
    }

    /** Removes media files that no note refers to (left behind by undo history or a crash). */
    suspend fun sweepOrphanMedia() {
        writeLock.withLock {
            val referenced = (dao.allBlocksJson() + versionDao.allBlocksJson())
                .flatMap { BlockJsonCodec.decode(it) }
                .flatMap { it.mediaFileNames() }
                .toSet()
            media.listNames(minAgeMs = ORPHAN_MIN_AGE_MS).filterNot { it in referenced }.forEach(media::delete)
        }
    }

    // endregion

    // region Folders

    /** Creates a folder. Returns null when [name] has no usable characters. */
    suspend fun createFolder(name: String): Folder? {
        val clean = FolderNames.normalize(name) ?: return null
        val now = System.currentTimeMillis()
        val folder = FolderEntity(BlockFactory.newId(), clean, now, now)
        folderDao.upsert(folder)
        tombstoneDao.clear(TombstoneKind.FOLDER.wire, folder.id)
        return folder.toFolder()
    }

    suspend fun renameFolder(id: String, name: String) {
        val clean = FolderNames.normalize(name) ?: return
        val existing = folderDao.get(id) ?: return
        folderDao.upsert(existing.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    /** Deletes the folder; its notes stay, and become unfiled. */
    suspend fun deleteFolder(id: String) {
        writeLock.withLock {
            val now = System.currentTimeMillis()
            dao.clearFolder(id, now)
            folderDao.delete(id)
            tombstoneDao.upsert(TombstoneEntity(TombstoneKind.FOLDER.wire, id, now))
        }
    }

    // endregion

    // region Import

    /** True when a note with [id] exists (in the trash too). */
    suspend fun exists(id: String): Boolean = dao.get(id) != null

    /**
     * Adds notes read from another app, keeping their own creation and edit times. A note whose id
     * already exists is left alone, so importing the same file twice never overwrites later edits.
     * Returns how many were added.
     */
    suspend fun importNotes(notes: List<Note>): Int = writeLock.withLock {
        var added = 0
        for (note in notes) {
            if (dao.get(note.id) != null) continue
            dao.upsert(note.toEntity(updatedAt = note.updatedAt))
            tombstoneDao.clear(TombstoneKind.NOTE.wire, note.id)
            added++
        }
        added
    }

    // endregion

    // region Sync

    /** Every note, folder and remembered deletion, without content (what a sync compares). */
    suspend fun syncEntries(): List<SyncEntry> = writeLock.withLock {
        dao.idsAndTimes().map { SyncEntry(TombstoneKind.NOTE, it.id, it.updatedAt, false) } +
            folderDao.idsAndTimes().map { SyncEntry(TombstoneKind.FOLDER, it.id, it.updatedAt, false) } +
            tombstoneDao.getAll().mapNotNull { t ->
                TombstoneKind.entries.firstOrNull { it.wire == t.kind }?.let { SyncEntry(it, t.id, t.deletedAt, true) }
            }
    }

    suspend fun notesForSync(ids: List<String>): List<BackupNote> =
        writeLock.withLock { ids.mapNotNull { dao.get(it)?.toBackupNote() } }

    suspend fun foldersForSync(ids: List<String>): List<BackupFolder> = writeLock.withLock {
        ids.mapNotNull { folderDao.get(it) }.map { BackupFolder(it.id, it.name, it.createdAt, it.updatedAt) }
    }

    /**
     * Stores a note received from the desktop exactly as sent (its edit time is kept). With
     * [keepLocalVersion] the note it replaces is first kept in the history. A folder this phone
     * does not have is dropped from the note.
     */
    suspend fun applyPulledNote(incoming: BackupNote, keepLocalVersion: Boolean) {
        writeLock.withLock {
            val previousEntity = dao.get(incoming.id)
            val previous = previousEntity?.toNote()
            if (previousEntity != null && keepLocalVersion) {
                captureVersion(previousEntity, incoming.title, incoming.blocks, force = true)
            }
            val folderKnown = incoming.folderId != null && folderDao.get(incoming.folderId) != null
            val note = incoming.toNote(folderKnown = folderKnown)
            dao.upsert(note.toEntity(updatedAt = incoming.updatedAt))
            tombstoneDao.clear(TombstoneKind.NOTE.wire, note.id)
            val changes = ReminderPlanner.reconcile(previous, note, System.currentTimeMillis(), ZoneId.systemDefault())
            changes.cancel.forEach(reminders::cancel)
            changes.schedule.forEach(reminders::schedule)
        }
    }

    suspend fun applyPulledFolder(incoming: BackupFolder) {
        writeLock.withLock {
            val name = FolderNames.normalize(incoming.name) ?: return@withLock
            folderDao.upsert(FolderEntity(incoming.id, name, incoming.createdAt, maxOf(incoming.updatedAt, incoming.createdAt)))
            tombstoneDao.clear(TombstoneKind.FOLDER.wire, incoming.id)
        }
    }

    /** Deletes something because the desktop deleted it at [deletedAt], and remembers that time. */
    suspend fun applyDeletion(kind: TombstoneKind, id: String, deletedAt: Long) {
        writeLock.withLock {
            when (kind) {
                TombstoneKind.NOTE -> {
                    deleteNotes(listOfNotNull(dao.get(id)), deletedAt)
                    tombstoneDao.upsert(TombstoneEntity(kind.wire, id, deletedAt))
                }
                TombstoneKind.FOLDER -> {
                    dao.clearFolderQuietly(id)
                    folderDao.delete(id)
                    tombstoneDao.upsert(TombstoneEntity(kind.wire, id, deletedAt))
                }
            }
        }
    }

    // endregion

    // region Backup

    /** Every note (trash included) and folder, as written to a backup. */
    suspend fun snapshotForBackup(appVersion: String): BackupFile = writeLock.withLock {
        BackupFile(
            formatVersion = BackupRules.FORMAT_VERSION,
            appVersion = appVersion,
            createdAt = System.currentTimeMillis(),
            folders = folderDao.getAll().map { BackupFolder(it.id, it.name, it.createdAt, it.updatedAt) },
            notes = (dao.allActive() + dao.allTrashed()).map { it.toBackupNote() },
        )
    }

    /**
     * Merges [backup] into the database. [installMedia] is asked to bring in a media file by name
     * (returns false when the backup did not contain it); it is only called for notes that are
     * actually added or replaced. Existing notes are never replaced by older copies.
     */
    suspend fun mergeBackup(backup: BackupFile, installMedia: (String) -> Unit): RestoreSummary =
        writeLock.withLock {
            val knownFolders = folderDao.getAll().map { it.id }.toMutableSet()
            backup.folders.forEach { folder ->
                val name = FolderNames.normalize(folder.name)
                if (name != null && knownFolders.add(folder.id)) {
                    folderDao.upsert(FolderEntity(folder.id, name, folder.createdAt, maxOf(folder.updatedAt, folder.createdAt)))
                    tombstoneDao.clear(TombstoneKind.FOLDER.wire, folder.id)
                }
            }

            var added = 0
            var updated = 0
            var skipped = 0
            for (incoming in backup.notes) {
                val decision = BackupRules.decide(dao.get(incoming.id)?.updatedAt, incoming.updatedAt)
                if (decision == MergeDecision.SKIP) {
                    skipped++
                    continue
                }
                val note = incoming.toNote(folderKnown = incoming.folderId in knownFolders)
                note.blocks.flatMap { it.mediaFileNames() }.distinct().forEach(installMedia)
                dao.upsert(note.toEntity(updatedAt = incoming.updatedAt))
                tombstoneDao.clear(TombstoneKind.NOTE.wire, note.id)
                if (decision == MergeDecision.ADD) added++ else updated++
            }

            dao.allActive().forEach { scheduleReminders(it.toNote()) }
            RestoreSummary(added, updated, skipped)
        }

    // endregion
}
