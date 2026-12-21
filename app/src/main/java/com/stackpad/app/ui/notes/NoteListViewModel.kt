package com.stackpad.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stackpad.app.AppContainer
import com.stackpad.app.data.NoteRepository
import com.stackpad.app.data.model.Folder
import com.stackpad.app.data.model.NoteSummary
import com.stackpad.app.data.prefs.ListLayout
import com.stackpad.app.data.prefs.ListPreferences
import com.stackpad.app.data.prefs.ThemeMode
import com.stackpad.app.data.prefs.ThemePreferences
import com.stackpad.app.domain.notes.FolderFilter
import com.stackpad.app.domain.notes.MenuCounts
import com.stackpad.app.domain.notes.NoteFilter
import com.stackpad.app.domain.notes.NoteOrganizer
import com.stackpad.app.domain.notes.ListOrder
import com.stackpad.app.domain.notes.TagCount
import com.stackpad.app.domain.notes.Tags
import com.stackpad.app.data.model.Note
import com.stackpad.app.data.prefs.SharePreferences
import com.stackpad.app.domain.share.ShareOptions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the note list screen shows. [notes] is null while the first result loads. */
data class NoteListUiState(
    val notes: List<NoteSummary>? = null,
    val folders: List<Folder> = emptyList(),
    val tags: List<TagCount> = emptyList(),
    val order: ListOrder = ListOrder(),
    val layout: ListLayout = ListLayout.LIST,
    val filter: NoteFilter = NoteFilter(),
)

class NoteListViewModel(
    private val repository: NoteRepository,
    private val themePreferences: ThemePreferences,
    private val listPreferences: ListPreferences,
    private val sharePreferences: SharePreferences,
) : ViewModel() {

    val shareOptions: StateFlow<ShareOptions> = sharePreferences.options
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShareOptions())
    val askBeforeSharing: StateFlow<Boolean> = sharePreferences.askEachTime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun saveShareOptions(options: ShareOptions, askEachTime: Boolean) {
        viewModelScope.launch { sharePreferences.save(options, askEachTime) }
    }

    /** Loads the whole note (the list only holds summaries) for copy, share and export. */
    fun loadNote(id: String, onLoaded: (Note?) -> Unit) {
        viewModelScope.launch { onLoaded(repository.load(id)) }
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(NoteFilter())

    /** Emits the id of a note that was just moved to the trash, so the screen can offer Undo. */
    private val _trashed = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val trashed: SharedFlow<String> = _trashed.asSharedFlow()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val summaries = _query
        .debounce(SEARCH_DEBOUNCE_MS)
        .flatMapLatest { repository.observeSummaries(it) }

    val state: StateFlow<NoteListUiState> = combine(
        summaries,
        repository.observeFolders(),
        repository.observeTagCounts(),
        // combine() only has typed overloads up to five flows, so sort and layout travel as a pair.
        combine(listPreferences.order, listPreferences.layout) { order, layout -> order to layout },
        _filter,
    ) { notes, folders, tags, (order, layout), filter ->
        // A filter pointing at a deleted folder or an unused tag quietly falls back to "all".
        val folder = filter.folder
        val folderOk = folder !is FolderFilter.InFolder || folders.any { it.id == folder.id }
        val tagOk = filter.tag == null || tags.any { it.tag == filter.tag }
        val effective = NoteFilter(
            folder = if (folderOk) folder else FolderFilter.All,
            tag = if (tagOk) filter.tag else null,
            pinnedOnly = filter.pinnedOnly,
            color = filter.color,
        )
        NoteListUiState(
            notes = NoteOrganizer.organize(notes, order.sort, effective, order.reversed),
            folders = folders,
            tags = tags,
            order = order,
            layout = layout,
            filter = effective,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NoteListUiState())

    /** Counts for the side menu's Home tab. All and pinned ignore the search and filters. */
    val menuCounts: StateFlow<MenuCounts> = combine(
        repository.observeSummaries(""),
        repository.observeTrashed(),
        repository.observeReminders(),
        repository.observeArchived(),
    ) { active, trashed, reminders, archived ->
        MenuCounts.of(active.map { it.pinned }, trashed.size, reminders.size, archived.size)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MenuCounts())

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ThemeMode.SYSTEM)

    fun setQuery(value: String) {
        _query.value = value
    }

    fun togglePin(note: NoteSummary) {
        viewModelScope.launch { repository.setPinned(note.id, !note.pinned) }
    }

    fun archive(id: String) {
        viewModelScope.launch { repository.setArchived(id, true) }
    }

    fun duplicate(id: String) {
        viewModelScope.launch { repository.duplicate(id) }
    }

    fun setColor(id: String, color: Int) {
        viewModelScope.launch { repository.setColor(id, color) }
    }

    /** Adds [tag] to the note, or removes it when [present] says the note already has it. */
    fun toggleTag(id: String, tag: String, present: Boolean) {
        viewModelScope.launch {
            if (present) repository.removeTag(id, tag) else repository.addTag(listOf(id), tag)
        }
    }

    fun moveToTrash(id: String) {
        viewModelScope.launch {
            repository.moveToTrash(id)
            _trashed.emit(id)
        }
    }

    /** Emits the ids of several notes that were just trashed together, so the screen can offer Undo. */
    private val _trashedMany = MutableSharedFlow<List<String>>(extraBufferCapacity = 4)
    val trashedMany: SharedFlow<List<String>> = _trashedMany.asSharedFlow()

    /** Pins the selected notes, or unpins them when they are all pinned already. */
    fun togglePinned(ids: Set<String>) {
        val selected = state.value.notes.orEmpty().filter { it.id in ids }
        if (selected.isEmpty()) return
        val pin = !selected.all { it.pinned }
        viewModelScope.launch { repository.setPinned(ids, pin) }
    }

    fun setFolder(ids: Set<String>, folderId: String?) {
        viewModelScope.launch { repository.setFolder(ids, folderId) }
    }

    fun addTag(ids: Set<String>, tag: String) {
        viewModelScope.launch { repository.addTag(ids, tag) }
    }

    fun moveToTrash(ids: Set<String>) {
        viewModelScope.launch {
            repository.moveToTrash(ids)
            _trashedMany.emit(ids.toList())
        }
    }

    fun restore(ids: List<String>) {
        viewModelScope.launch { repository.restore(ids) }
    }

    /** Restricts the list to one note color, or any color when null. */
    fun setColorFilter(color: Int?) {
        _filter.value = _filter.value.copy(color = color)
    }

    fun restore(id: String) {
        viewModelScope.launch { repository.restore(id) }
    }

    fun setOrder(order: ListOrder) {
        viewModelScope.launch { listPreferences.setOrder(order) }
    }

    fun setLayout(layout: ListLayout) {
        viewModelScope.launch { listPreferences.setLayout(layout) }
    }

    fun selectFolder(folder: FolderFilter) {
        _filter.value = _filter.value.copy(folder = folder)
    }

    /** Shows every note again: clears the folder, tag and pinned filters. */
    fun showAll() {
        _filter.value = NoteFilter()
    }

    /** Shows only pinned notes, or all notes again when it is already on. */
    fun togglePinnedOnly() {
        _filter.value = _filter.value.copy(pinnedOnly = !_filter.value.pinnedOnly)
    }

    /** Sets the tag filter directly (null = any tag). */
    fun setTagFilter(tag: String?) {
        _filter.value = _filter.value.copy(tag = tag)
    }

    /** Selecting the active tag again clears it. */
    fun toggleTag(tag: String) {
        val current = _filter.value
        _filter.value = current.copy(tag = if (current.tag == tag) null else tag)
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            repository.createFolder(name)?.let { selectFolder(FolderFilter.InFolder(it.id)) }
        }
    }

    fun renameFolder(id: String, name: String) {
        viewModelScope.launch { repository.renameFolder(id, name) }
    }

    fun deleteFolder(id: String) {
        viewModelScope.launch {
            repository.deleteFolder(id)
            if ((_filter.value.folder as? FolderFilter.InFolder)?.id == id) selectFolder(FolderFilter.All)
        }
    }

    /** Renames a tag on every note. If the list is filtered by it, the filter follows the new name. */
    fun renameTag(tag: String, newName: String) {
        viewModelScope.launch {
            repository.renameTag(tag, newName)
            val renamed = Tags.normalize(newName)
            if (renamed != null && _filter.value.tag == tag) setTagFilter(renamed)
        }
    }

    /** Removes a tag from every note. A filter on it falls back to "all" by itself. */
    fun deleteTag(tag: String) {
        viewModelScope.launch { repository.deleteTag(tag) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { themePreferences.setThemeMode(mode) }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 150L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                NoteListViewModel(container.repository, container.themePreferences, container.listPreferences, container.sharePreferences)
            }
        }
    }
}
