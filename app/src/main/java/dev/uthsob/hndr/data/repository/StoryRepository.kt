package dev.uthsob.hndr.data.repository

import android.util.LruCache
import androidx.room.withTransaction
import dev.uthsob.hndr.core.database.ArticleMetadataEntity
import dev.uthsob.hndr.core.database.FeedCacheEntity
import dev.uthsob.hndr.core.database.HackerDeckDatabase
import dev.uthsob.hndr.core.database.SavedStoryEntity
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.core.database.SwipeHistoryEntity
import dev.uthsob.hndr.core.network.limitedHtml
import dev.uthsob.hndr.data.mapper.toStoryEntity
import dev.uthsob.hndr.data.metadata.ArticleExtractor
import dev.uthsob.hndr.data.metadata.ExtractedArticle
import dev.uthsob.hndr.data.metadata.MetadataParser
import dev.uthsob.hndr.data.remote.HnApi
import dev.uthsob.hndr.data.remote.HnItemDto
import dev.uthsob.hndr.data.remote.HnUserDto
import dev.uthsob.hndr.data.remote.itemOrNull
import dev.uthsob.hndr.data.remote.userOrNull
import dev.uthsob.hndr.app.di.ExternalClient
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.SwipeDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class FeedIds(val ids: List<Long>, val fromCache: Boolean)
data class StoryBatch(val stories: List<StoryEntity>, val failures: Int)
data class UndoResult(val entry: SwipeHistoryEntity, val story: StoryEntity?)

@Singleton
class StoryRepository @Inject constructor(
    private val api: HnApi,
    private val db: HackerDeckDatabase,
    @ExternalClient private val external: OkHttpClient,
) {
    private val storyDao = db.storyDao()
    private val swipeDao = db.swipeDao()
    private val libraryDao = db.libraryDao()

    /** Caps simultaneous HN item requests across the app (feed prefetch + comments). */
    private val itemLimiter = Semaphore(8)
    private val externalLimiter = Semaphore(3)
    private val commentCache = LruCache<Long, HnItemDto>(600)

    // ---------- feeds & stories ----------

    /** Network first; falls back to the last cached id list so the deck still works offline. */
    suspend fun feedIds(feed: Feed): FeedIds = withContext(Dispatchers.IO) {
        try {
            val ids = retrying { api.feed(feed.endpoint) }.distinct()
            storyDao.upsertFeed(FeedCacheEntity(feed.name, ids, System.currentTimeMillis()))
            FeedIds(ids, fromCache = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cached = storyDao.feed(feed.name) ?: throw e
            FeedIds(cached.ids, fromCache = true)
        }
    }

    /** Stories the deck must never show again (saved always; swiped when [hideDismissed]). */
    suspend fun excludedIds(hideDismissed: Boolean): Set<Long> =
        if (hideDismissed) (swipeDao.swipedIds() + libraryDao.savedIds()).toSet() else libraryDao.savedIds().toSet()

    /**
     * Loads stories in [ids] order with bounded concurrency. Fresh cached rows skip the network;
     * on network failure a stale cached row is used. Deleted/dead items are dropped.
     */
    suspend fun loadStories(ids: List<Long>, maxAgeMs: Long = 10 * 60_000): StoryBatch = coroutineScope {
        val cached = storyDao.getMany(ids).associateBy { it.id }
        val now = System.currentTimeMillis()
        val failures = java.util.concurrent.atomic.AtomicInteger()
        val results = ids.map { id ->
            async {
                val c = cached[id]
                if (c != null && now - c.fetchedAt < maxAgeMs) return@async c
                try {
                    fetchStory(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (c == null) failures.incrementAndGet()
                    c
                }
            }
        }.awaitAll()
        StoryBatch(results.filterNotNull(), failures.get())
    }

    /** Throws on network failure; null when the item is gone, deleted or not a story. */
    private suspend fun fetchStory(id: Long): StoryEntity? {
        val dto = itemLimiter.withPermit { retrying { api.itemOrNull(id) } } ?: return null
        return dto.toStoryEntity()?.also { storyDao.upsert(it) }
    }

    suspend fun story(id: Long): StoryEntity? = storyDao.get(id)
    fun observeStory(id: Long): Flow<StoryEntity?> = storyDao.observe(id)

    /** Refreshes points/comments. Keeps the cached copy if HN no longer serves the item. */
    suspend fun refreshStory(id: Long): Result<StoryEntity?> = runCatching { fetchStory(id) ?: storyDao.get(id) }
        .onFailure { if (it is CancellationException) throw it }

    // ---------- swipes ----------

    /** Story row, swipe history and bookmark are written in one transaction. */
    suspend fun recordSwipe(story: StoryEntity, direction: SwipeDirection, feed: Feed, at: Long = System.currentTimeMillis()) {
        db.withTransaction {
            storyDao.upsert(story)
            val wasSaved = libraryDao.isSaved(story.id)
            swipeDao.insert(SwipeHistoryEntity(storyId = story.id, direction = direction.name, feed = feed.name, timestamp = at, wasSavedBefore = wasSaved))
            if (direction == SwipeDirection.SAVE && !wasSaved) libraryDao.insert(SavedStoryEntity(story.id, savedAt = at))
        }
    }

    /** Reverses the most recent swipe: removes its history row and any bookmark that swipe created. */
    suspend fun undoLastSwipe(): UndoResult? = db.withTransaction {
        val last = swipeDao.latest() ?: return@withTransaction null
        swipeDao.delete(last.id)
        if (last.direction == SwipeDirection.SAVE.name && !last.wasSavedBefore) libraryDao.delete(listOf(last.storyId))
        UndoResult(last, storyDao.get(last.storyId))
    }

    suspend fun hasSwipeHistory(): Boolean = swipeDao.latest() != null

    fun dismissedStories() = swipeDao.dismissedStories()
    suspend fun undismiss(id: Long) = swipeDao.undismiss(id)

    // ---------- comments & users ----------

    suspend fun items(ids: List<Long>): List<Pair<Long, Result<HnItemDto?>>> = coroutineScope {
        ids.map { id ->
            async {
                id to (commentCache.get(id)?.let { Result.success(it) } ?: runCatching {
                    itemLimiter.withPermit { retrying { api.itemOrNull(id) } }?.also { commentCache.put(id, it) }
                }.onFailure { if (it is CancellationException) throw it })
            }
        }.awaitAll()
    }

    suspend fun user(name: String): HnUserDto? = retrying { api.userOrNull(name) }

    // ---------- external article content ----------

    fun observeMetadata(id: Long) = storyDao.observeMetadata(id)

    /** Lazy, cached Open Graph lookup. Failures are cached for a day so we don't hammer sites. */
    suspend fun metadata(story: StoryEntity): ArticleMetadataEntity? {
        val url = story.url ?: return null
        val now = System.currentTimeMillis()
        storyDao.metadata(story.id)?.let { if (it.success || now - it.fetchedAt < 86_400_000) return it.takeIf { m -> m.success } }
        val parsed = withContext(Dispatchers.IO) {
            externalLimiter.withPermit {
                runCatching {
                    external.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                        val finalUrl = resp.request.url.toString()
                        resp.limitedHtml(512 * 1024)?.let { MetadataParser.parse(it, finalUrl) }
                    }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
        }
        val entity = ArticleMetadataEntity(story.id, parsed?.description, parsed?.imageUrl, parsed?.faviconUrl, now, success = parsed != null)
        storyDao.upsertMetadata(entity)
        return entity.takeIf { it.success }
    }

    suspend fun article(url: String): ExtractedArticle? = withContext(Dispatchers.IO) {
        external.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            resp.limitedHtml(2L * 1024 * 1024)?.let { ArticleExtractor.extract(it, finalUrl) }
        }
    }

    private suspend fun <T> retrying(block: suspend () -> T): T {
        repeat(2) { attempt ->
            try {
                return block()
            } catch (e: IOException) {
                delay(300L * (attempt + 1))
            }
        }
        return block()
    }
}
