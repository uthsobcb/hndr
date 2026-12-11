package dev.uthsob.hndr.feature.story

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dev.uthsob.hndr.app.navigation.StoryRoute
import dev.uthsob.hndr.core.database.CollectionWithCount
import dev.uthsob.hndr.core.network.ConnectivityMonitor
import dev.uthsob.hndr.data.remote.HnUserDto
import dev.uthsob.hndr.data.repository.DuplicateCollectionException
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.data.repository.StoryRepository
import dev.uthsob.hndr.feature.comments.CommentTree
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UserState {
    data object Loading : UserState
    data class Loaded(val user: HnUserDto) : UserState
    data object Failed : UserState
}

@HiltViewModel
class StoryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val stories: StoryRepository,
    private val library: LibraryRepository,
    settingsRepo: SettingsRepository,
    connectivity: ConnectivityMonitor,
) : ViewModel() {
    val storyId = savedState.toRoute<StoryRoute>().id
    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    val story = stories.observeStory(storyId).state(null)
    val saved = library.observeSaved(storyId).state(null)
    val metadata = stories.observeMetadata(storyId).map { it?.takeIf { m -> m.success } }.state(null)
    val collections: StateFlow<List<CollectionWithCount>> = library.collections().state(emptyList())
    val storyCollections = library.collectionIdsFor(storyId).map { it.toSet() }.state(emptySet())
    val settings = settingsRepo.settings.state(null)
    val online = connectivity.isOnline

    private val _missing = MutableStateFlow(false)
    /** True when the story isn't cached and couldn't be fetched (deleted or offline). */
    val missing = _missing.asStateFlow()

    private val _comments = MutableStateFlow<CommentTree?>(null)
    val comments = _comments.asStateFlow()
    private val _user = MutableStateFlow<UserState?>(null)
    val user = _user.asStateFlow()
    private val messages = Channel<String>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    private val pageJobs = mutableMapOf<Long, Job>()

    init {
        viewModelScope.launch {
            val cached = stories.story(storyId)
            val fresh = if (cached == null) stories.loadStories(listOf(storyId)).stories.firstOrNull() else stories.refreshStory(storyId).getOrNull() ?: cached
            if (fresh == null) { _missing.value = true; return@launch }
            library.recordOpened(storyId)
            _comments.value = CommentTree(storyId, fresh.kids)
            loadMore(storyId)
            if (settingsRepo.current().fetchMetadata) stories.metadata(fresh)
        }
    }

    fun loadMore(parentId: Long) {
        val tree = _comments.value ?: return
        if (pageJobs[parentId]?.isActive == true) return
        val slice = tree.nextSlice(parentId, if (parentId == storyId) 20 else 10)
        if (slice.isEmpty()) return
        _comments.update { it?.markLoading(parentId) }
        pageJobs[parentId] = viewModelScope.launch {
            val results = stories.items(slice)
            _comments.update { it?.applyResults(parentId, results) }
        }
    }

    fun toggleCollapse(id: Long) = _comments.update { it?.toggle(id) }

    fun toggleSaved() = viewModelScope.launch {
        val s = story.value ?: return@launch
        if (saved.value != null) library.remove(listOf(s.id)) else library.save(s)
    }

    fun setRead(read: Boolean) = viewModelScope.launch { library.setRead(listOf(storyId), read) }

    /** Opening the article counts as reading it, for saved stories only. */
    fun onArticleOpened() = viewModelScope.launch { if (saved.value != null) library.setRead(listOf(storyId), true) }

    fun applyCollections(selected: Set<Long>) = viewModelScope.launch {
        val s = story.value ?: return@launch
        if (selected.isNotEmpty() && saved.value == null) library.save(s)
        val current = storyCollections.value
        (selected - current).forEach { library.addToCollection(it, listOf(storyId)) }
        (current - selected).forEach { library.removeFromCollection(it, listOf(storyId)) }
    }

    fun createCollection(name: String) = viewModelScope.launch {
        try { library.createCollection(name) } catch (e: DuplicateCollectionException) { messages.send(e.message!!) }
    }

    fun loadUser(name: String) {
        _user.value = UserState.Loading
        viewModelScope.launch {
            _user.value = try {
                stories.user(name)?.let { UserState.Loaded(it) } ?: UserState.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UserState.Failed
            }
        }
    }

    fun dismissUser() { _user.value = null }

}
