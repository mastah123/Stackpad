package com.stackpad.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.stackpad.app.audio.AudioPlayer
import com.stackpad.app.audio.AudioRecorder
import com.stackpad.app.data.NoteRepository
import com.stackpad.app.data.backup.AutoBackupManager
import com.stackpad.app.data.backup.AutoBackupWriter
import com.stackpad.app.data.backup.BackupManager
import com.stackpad.app.data.export.NotesArchiveExporter
import com.stackpad.app.data.prefs.AutoBackupPreferences
import com.stackpad.app.data.media.PictureTextReader
import com.stackpad.app.data.share.SharedNoteCreator
import com.stackpad.app.data.db.MIGRATION_1_2
import com.stackpad.app.data.db.MIGRATION_2_3
import com.stackpad.app.data.db.MIGRATION_3_4
import com.stackpad.app.data.db.MIGRATION_4_5
import com.stackpad.app.data.db.MIGRATION_5_6
import com.stackpad.app.data.db.MIGRATION_6_7
import com.stackpad.app.data.db.StackpadDatabase
import com.stackpad.app.data.importing.DocxImporter
import com.stackpad.app.data.importing.EvernoteImporter
import com.stackpad.app.data.importing.Importers
import com.stackpad.app.data.importing.KeepImporter
import com.stackpad.app.data.importing.PdfImporter
import com.stackpad.app.data.importing.TextFileImporter
import com.stackpad.app.data.share.OpenedFileNoteCreator
import com.stackpad.app.data.link.LinkPreviewFetcher
import com.stackpad.app.data.media.ImageEditSaver
import com.stackpad.app.data.media.MediaStorage
import com.stackpad.app.data.media.ThumbnailStore
import com.stackpad.app.data.prefs.ListPreferences
import com.stackpad.app.data.prefs.SharePreferences
import com.stackpad.app.data.prefs.SyncIdentity
import com.stackpad.app.data.sync.SyncManager
import com.stackpad.app.data.prefs.SecurityPreferences
import com.stackpad.app.data.prefs.ThemePreferences
import com.stackpad.app.notifications.AlarmReminderScheduler
import com.stackpad.app.widget.WidgetContent
import com.stackpad.app.widget.WidgetRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hand-rolled dependency container shared by the whole app. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database: StackpadDatabase =
        Room.databaseBuilder(appContext, StackpadDatabase::class.java, "stackpad.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    val mediaStorage = MediaStorage(appContext)
    val linkPreviewFetcher = LinkPreviewFetcher(mediaStorage)
    val thumbnailStore = ThumbnailStore(appContext, mediaStorage)
    val imageEditSaver = ImageEditSaver(mediaStorage)
    val repository = NoteRepository(
        database.noteDao(),
        database.folderDao(),
        database.versionDao(),
        database.tombstoneDao(),
        mediaStorage,
        AlarmReminderScheduler(appContext),
        appScope,
    )
    val themePreferences = ThemePreferences(appContext)
    val listPreferences = ListPreferences(appContext)
    val sharePreferences = SharePreferences(appContext)
    val syncIdentity = SyncIdentity(appContext)
    val pairedDeviceDao = database.pairedDeviceDao()
    val securityPreferences = SecurityPreferences(appContext)
    val audioPlayer = AudioPlayer()
    val syncManager = SyncManager(appContext, repository, mediaStorage, syncIdentity, pairedDeviceDao)

    val importers = Importers(
        keep = KeepImporter(appContext, repository, mediaStorage),
        text = TextFileImporter(appContext, repository, mediaStorage),
        evernote = EvernoteImporter(appContext, repository, mediaStorage),
        word = DocxImporter(appContext, repository, mediaStorage),
        pdf = PdfImporter(appContext, repository, mediaStorage),
    )

    val backupManager = BackupManager(
        appContext,
        repository,
        mediaStorage,
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull().orEmpty(),
    )

    val notesArchiveExporter = NotesArchiveExporter(repository, mediaStorage, backupManager.appVersion)

    val autoBackup = AutoBackupManager(
        appContext,
        AutoBackupPreferences(appContext),
        AutoBackupWriter(appContext, backupManager),
    )

    val sharedNoteCreator = SharedNoteCreator(repository, mediaStorage)
    val openedFileNoteCreator = OpenedFileNoteCreator(appContext, repository)

    val pictureTextReader = PictureTextReader()

    /** Redraws the home-screen widget with the latest note (or "Locked"). [onDone] runs afterwards. */
    fun refreshWidget(onDone: () -> Unit = {}) {
        appScope.launch {
            try {
                val content = when {
                    securityPreferences.appLockEnabled.first() -> WidgetContent.Locked
                    else -> repository.latestSummary()?.let { WidgetContent.Latest(it) } ?: WidgetContent.Empty
                }
                WidgetRenderer.push(appContext, content)
            } finally {
                onDone()
            }
        }
    }

    /** Housekeeping at launch: erase expired trash, then remove unreferenced media files. */
    fun runStartupCleanup() {
        appScope.launch {
            repository.purgeExpiredTrash()
            repository.sweepOrphanMedia()
            repository.rescheduleAllReminders()
        }
    }

    /** Re-creates reminder alarms that the system dropped (after a reboot or an app update). */
    fun rescheduleReminders(): Job = appScope.launch { repository.rescheduleAllReminders() }

    fun createAudioRecorder(): AudioRecorder = AudioRecorder(appContext)
}

class StackpadApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.runStartupCleanup()
    }
}
