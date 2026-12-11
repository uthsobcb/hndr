package dev.uthsob.hndr.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.uthsob.hndr.core.database.ArticleMetadataEntity
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.core.network.ConnectivityMonitor
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.data.repository.StoryRepository
import dev.uthsob.hndr.domain.model.DailyDeckStatus
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.SwipeDirection
import dev.uthsob.hndr.domain.model.dayBounds
import dev.uthsob.hndr.domain.model.unseenIds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class DiscoverUiState(
    val feed: Feed = Feed.TOP,
    val deck: List<StoryEntity> = emptyList(),
    val metadata: Map<Long, ArticleMetadataEntity> = emptyMap(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
    val canUndo: Boolean = false,
    /** Story id + side it left from, so an undone card animates back in. */
    val restored: Pair<Long, SwipeDir>? = null,
)

sealed interface DiscoverEvent {
    data class Swiped(val direction: SwipeDirection, val title: String) : DiscoverEvent
    data class Undone(val title: String) : DiscoverEvent
    data class Message(val text: String) : DiscoverEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val stories: StoryRepository,
    private val library: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    connectivity: ConnectivityMonitor,
) : ViewModel() {
    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()
    private val _events = Channel<DiscoverEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    val online = connectivity.isOnline

    private val today = MutableStateFlow(LocalDate.now())
    val daily: StateFlow<DailyDeckStatus?> = combine(settingsRepo.settings, today) { s, d -> s.dailyDeckSize to d }
        .flatMapLatest { (size, date) ->
            val (start, end) = dayBounds(date, ZoneId.systemDefault())
            combine(library.swipeCounts(start, end), library.observeDailyDeck(date.toString())) { counts, deck ->
                DailyDeckStatus(size, counts.saved + counts.skipped, counts.saved, counts.skipped, deck?.continuedUnlimited == true)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Ids of the active feed not yet turned into cards, in feed order.
    private var pending: List<Long> = emptyList()
    private var cursor = 0
    /** Swiped this session; excluded even when "hide dismissed" is off so nothing bounces straight back. */
    private val sessionSwiped = mutableSetOf<Long>()
    private val requestedMetadata = mutableSetOf<Long>()
    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private val writeLock = Mutex()

    init {
        viewModelScope.launch {
            val s = settingsRepo.current()
            loadFeed(s.defaultFeed)
            _state.update { it.copy(canUndo = stories.hasSwipeHistory()) }
        }
    }

    fun onResume() { today.value = LocalDate.now() }

    fun selectFeed(feed: Feed) {
        if (feed == _state.value.feed && _state.value.deck.isNotEmpty()) return
        loadFeed(feed)
    }

    fun refresh() = loadFeed(_state.value.feed)

    private fun loadFeed(feed: Feed) {
        loadJob?.cancel(); moreJob?.cancel()
        _state.update { it.copy(feed = feed, deck = emptyList(), loading = true, error = null, restored = null) }
        loadJob = viewModelScope.launch {
            try {
                val ids = stories.feedIds(feed)
                val excluded = stories.excludedIds(settingsRepo.current().hideDismissed) + sessionSwiped
                pending = unseenIds(ids.ids, excluded, emptySet())
                cursor = 0
                _state.update { it.copy(fromCache = ids.fromCache) }
                // Small first batch so the first card shows quickly; the rest prefetches right after.
                loadMore(5)
                _state.update { it.copy(loading = false) }
                ensureBuffer()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = errorMessage(e)) }
            }
        }
    }

    /** Appends up to [count] cards, skipping deleted items, until something loads or ids run out. */
    private suspend fun loadMore(count: Int) {
        while (cursor < pending.size) {
            val slice = pending.subList(cursor, minOf(cursor + count, pending.size)).toList()
            cursor += slice.size
            val batch = stories.loadStories(slice)
            if (batch.stories.isEmpty() && batch.failures > 0 && _state.value.deck.isEmpty()) {
                cursor -= slice.size
                throw IOException("Couldn't load stories")
            }
            _state.update { st ->
                val have = st.deck.mapTo(HashSet()) { it.id }
                st.copy(deck = st.deck + batch.stories.filter { it.id !in have && it.id !in sessionSwiped })
            }
            fetchMetadataForTop()
            if (batch.stories.isNotEmpty()) return
        }
    }

    private fun ensureBuffer() {
        if (_state.value.deck.size >= 6 || cursor >= pending.size || moreJob?.isActive == true) return
        moreJob = viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            try {
                loadMore(10)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.deck.isEmpty()) _state.update { it.copy(error = errorMessage(e)) }
            } finally {
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }

    private fun fetchMetadataForTop() {
        viewModelScope.launch {
            if (!settingsRepo.current().fetchMetadata) return@launch
            _state.value.deck.take(3).filter { it.url != null && requestedMetadata.add(it.id) }.forEach { story ->
                launch {
                    stories.metadata(story)?.let { m -> _state.update { it.copy(metadata = it.metadata + (story.id to m)) } }
                }
            }
        }
    }

    /** Called once the card has left the screen. UP never removes the card. */
    fun onSwiped(story: StoryEntity, dir: SwipeDir) {
        if (dir == SwipeDir.UP) return
        if (!sessionSwiped.add(story.id)) return // duplicate event
        val direction = if (dir == SwipeDir.RIGHT) SwipeDirection.SAVE else SwipeDirection.DISMISS
        val feed = _state.value.feed
        _state.update { st -> st.copy(deck = st.deck.filterNot { it.id == story.id }, restored = null) }
        fetchMetadataForTop()
        ensureBuffer()
        today.value = LocalDate.now()
        viewModelScope.launch {
            try {
                writeLock.withLock {
                    library.ensureDailyDeck(LocalDate.now().toString(), settingsRepo.current().dailyDeckSize)
                    stories.recordSwipe(story, direction, feed)
                }
                _state.update { it.copy(canUndo = true) }
                _events.send(DiscoverEvent.Swiped(direction, story.title))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Put the card back: the database is the source of truth and the write didn't happen.
                sessionSwiped.remove(story.id)
                _state.update { st -> st.copy(deck = listOf(story) + st.deck.filterNot { it.id == story.id }) }
                _events.send(DiscoverEvent.Message("Couldn't record that swipe. Please try again."))
            }
        }
    }

    fun undo() {
        viewModelScope.launch {
            val result = writeLock.withLock { runCatching { stories.undoLastSwipe() }.getOrNull() }
            if (result == null) {
                _state.update { it.copy(canUndo = false) }
                return@launch
            }
            val story = result.story ?: stories.loadStories(listOf(result.entry.storyId)).stories.firstOrNull()
            sessionSwiped.remove(result.entry.storyId)
            val from = if (result.entry.direction == SwipeDirection.SAVE.name) SwipeDir.RIGHT else SwipeDir.LEFT
            _state.update { st ->
                st.copy(
                    deck = listOfNotNull(story) + st.deck.filterNot { it.id == result.entry.storyId },
                    restored = story?.let { it.id to from },
                    canUndo = stories.hasSwipeHistory(),
                )
            }
            fetchMetadataForTop()
            _events.send(DiscoverEvent.Undone(story?.title ?: "story"))
        }
    }

    fun continueDailyDeck() {
        viewModelScope.launch { library.continueDailyDeck(LocalDate.now().toString(), settingsRepo.current().dailyDeckSize) }
    }

    private fun errorMessage(e: Exception) = when (e) {
        is java.net.SocketTimeoutException -> "Hacker News is taking too long to respond."
        is IOException -> "Couldn't reach Hacker News. Check your connection."
        is kotlinx.serialization.SerializationException -> "Hacker News sent an unexpected response."
        else -> "Something went wrong while loading stories."
    }
}
