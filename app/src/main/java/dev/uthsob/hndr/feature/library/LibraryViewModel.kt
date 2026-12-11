package dev.uthsob.hndr.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.uthsob.hndr.core.database.LibraryItem
import dev.uthsob.hndr.data.repository.DuplicateCollectionException
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.data.repository.StoryRepository
import dev.uthsob.hndr.domain.model.LibraryFilter
import dev.uthsob.hndr.domain.model.LibrarySort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A toast; [undo] adds an Undo action. */
data class LibraryMessage(val text: String, val undo: (() -> Unit)? = null)

/** null filter = Collections tab. */
data class LibraryQuery(val filter: LibraryFilter? = LibraryFilter.ALL, val sort: LibrarySort = LibrarySort.RECENT, val search: String = "")

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    val query = MutableStateFlow(LibraryQuery())
    val selection = MutableStateFlow<Set<Long>>(emptySet())
    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    /** null while the first query is running, so we don't flash an empty state. */
    val items: StateFlow<List<LibraryItem>?> = query.debounce { if (it.search.isEmpty()) 0 else 200 }
        .flatMapLatest { q -> library.library(q.filter ?: LibraryFilter.ALL, q.sort, q.search) }
        .state(null)
    val total = library.totalCount().state(0)
    val unread = library.unreadCount().state(0)
    val collections = library.collections().state(emptyList())
    val settings = settingsRepo.settings.state(null)
    private val _messages = Channel<LibraryMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun setFilter(f: LibraryFilter?) { query.update { it.copy(filter = f) }; selection.value = emptySet() }
    fun setSort(s: LibrarySort) = query.update { it.copy(sort = s) }
    fun setSearch(s: String) = query.update { it.copy(search = s.take(100)) }
    fun toggleSelect(id: Long) = selection.update { if (id in it) it - id else it + id }
    fun clearSelection() { selection.value = emptySet() }
    fun toggleLayout() = viewModelScope.launch { settingsRepo.update { it.copy(libraryCompact = !it.libraryCompact) } }

    fun setRead(ids: Collection<Long>, read: Boolean) = act { library.setRead(ids.toList(), read) }
    fun setArchived(ids: Collection<Long>, archived: Boolean): Job = act {
        val list = ids.toList()
        library.setArchived(list, archived)
        val what = if (list.size == 1) "" else " ${list.size} stories"
        _messages.send(LibraryMessage(if (archived) "Archived$what" else "Moved$what back to library") { setArchivedQuietly(list, !archived) })
    }
    private fun setArchivedQuietly(ids: List<Long>, archived: Boolean) = act { library.setArchived(ids, archived) }

    fun remove(ids: Collection<Long>) = act {
        val removed = library.remove(ids.toList())
        val text = if (ids.size == 1) "Removed from library" else "Removed ${ids.size} stories"
        _messages.send(LibraryMessage(text) { act { library.restore(removed) } })
    }
    fun addToCollections(ids: Collection<Long>, collectionIds: Set<Long>) = act { collectionIds.forEach { library.addToCollection(it, ids.toList()) } }
    fun markOpened(id: Long) = act { library.setRead(listOf(id), true) }

    fun createCollection(name: String) = viewModelScope.launch {
        try { library.createCollection(name) } catch (e: DuplicateCollectionException) { _messages.send(LibraryMessage(e.message!!)) }
    }

    private fun act(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block(); selection.value = emptySet()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _messages.send(LibraryMessage("Couldn't update your library. Please try again."))
        }
    }
}

@HiltViewModel
class DismissedViewModel @Inject constructor(private val stories: StoryRepository, private val library: LibraryRepository) : ViewModel() {
    val items = stories.dismissedStories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    fun restore(id: Long) = viewModelScope.launch { stories.undismiss(id) }
    fun save(id: Long) = viewModelScope.launch { stories.story(id)?.let { library.save(it) } }
    fun clearAll() = viewModelScope.launch { library.clearDismissed() }
}
