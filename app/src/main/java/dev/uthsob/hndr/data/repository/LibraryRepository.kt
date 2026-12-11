package dev.uthsob.hndr.data.repository

import androidx.room.withTransaction
import dev.uthsob.hndr.core.common.domainOf
import dev.uthsob.hndr.core.database.CollectionEntity
import dev.uthsob.hndr.core.database.CollectionStoryCrossRef
import dev.uthsob.hndr.core.database.DailyDeckEntity
import dev.uthsob.hndr.core.database.HackerDeckDatabase
import dev.uthsob.hndr.core.database.ReadingHistoryEntity
import dev.uthsob.hndr.core.database.SavedStoryEntity
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.domain.model.LibraryFilter
import dev.uthsob.hndr.domain.model.LibrarySort
import javax.inject.Inject
import javax.inject.Singleton

class DuplicateCollectionException : Exception("A collection with that name already exists.")

@Singleton
class LibraryRepository @Inject constructor(private val db: HackerDeckDatabase) {
    private val library = db.libraryDao()
    private val collections = db.collectionDao()
    private val activity = db.activityDao()
    private val stories = db.storyDao()
    private val swipes = db.swipeDao()

    // ---- saved stories ----
    fun library(filter: LibraryFilter, sort: LibrarySort, query: String) =
        library.library(filter.ordinal, sort.ordinal, query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"))
    fun totalCount() = library.observeTotal()
    fun unreadCount() = library.observeUnread()
    fun observeSaved(id: Long) = library.observe(id)

    suspend fun save(story: StoryEntity) = db.withTransaction {
        stories.upsert(story)
        library.insert(SavedStoryEntity(story.id, System.currentTimeMillis()))
    }
    /** Removes saved stories and returns what's needed to put them back exactly, collections included. */
    suspend fun remove(ids: List<Long>): RemovedStories = db.withTransaction {
        RemovedStories(library.byIds(ids), collections.refsFor(ids)).also { library.delete(ids) }
    }
    suspend fun restore(removed: RemovedStories) = db.withTransaction {
        library.insertAll(removed.saved)
        collections.addRefs(removed.refs)
    }
    suspend fun setRead(ids: List<Long>, read: Boolean) = library.setRead(ids, read)
    suspend fun setArchived(ids: List<Long>, archived: Boolean) = library.setArchived(ids, archived)

    // ---- collections ----
    fun collections() = collections.observeAll()
    fun collection(id: Long) = collections.observe(id)
    fun collectionItems(id: Long) = library.collectionItems(id)
    fun collectionIdsFor(storyId: Long) = collections.collectionIdsFor(storyId)

    suspend fun createCollection(name: String): Long {
        val clean = name.trim().take(60)
        require(clean.isNotEmpty())
        if (collections.idByName(clean) != null) throw DuplicateCollectionException()
        return collections.insert(CollectionEntity(name = clean, createdAt = System.currentTimeMillis()))
    }
    suspend fun renameCollection(id: Long, name: String) {
        val clean = name.trim().take(60)
        require(clean.isNotEmpty())
        val existing = collections.idByName(clean)
        if (existing != null && existing != id) throw DuplicateCollectionException()
        collections.rename(id, clean)
    }
    /** Removes only the collection and its memberships; saved stories stay. */
    suspend fun deleteCollection(id: Long) = collections.delete(id)
    suspend fun addToCollection(collectionId: Long, storyIds: List<Long>) = collections.addRefs(storyIds.map { CollectionStoryCrossRef(collectionId, it) })
    suspend fun removeFromCollection(collectionId: Long, storyIds: List<Long>) = collections.removeRefs(collectionId, storyIds)

    // ---- reading history & activity ----
    suspend fun recordOpened(storyId: Long): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        library.touch(storyId, now)
        activity.insertReading(ReadingHistoryEntity(storyId = storyId, openedAt = now))
    }
    suspend fun markReadingCompleted(historyId: Long, storyId: Long) = db.withTransaction {
        activity.markCompleted(historyId)
        library.setRead(listOf(storyId), true)
    }
    fun recentlyViewed(limit: Int = 10) = activity.recentlyViewed(limit)
    fun topDomains(limit: Int = 5) = library.topDomains(limit)
    fun readCount() = library.observeReadCount()
    fun savedCount() = library.observeSavedCount()
    fun swipeCount() = swipes.observeCount()
    fun swipeCounts(since: Long, until: Long) = swipes.countsBetween(since, until)
    fun swipeEventsSince(since: Long) = swipes.eventsSince(since)

    fun observeDailyDeck(date: String) = activity.observeDeck(date)
    suspend fun continueDailyDeck(date: String, size: Int) =
        activity.upsertDeck(DailyDeckEntity(date, size, continuedUnlimited = true))
    suspend fun ensureDailyDeck(date: String, size: Int) {
        if (activity.deck(date) == null) activity.upsertDeck(DailyDeckEntity(date, size))
    }

    // ---- backup ----
    suspend fun exportBackup(): Backup {
        val items = library.allSaved()
        val refs = collections.allRefs().groupBy({ it.collectionId }, { it.storyId })
        return Backup(
            exportedAt = System.currentTimeMillis(),
            stories = items.map {
                BackupStory(it.story.id, it.story.title, it.story.url, it.story.author, it.story.time, it.story.score,
                    it.story.comments, it.story.type, it.story.text, it.savedAt, it.isRead, it.isArchived)
            },
            collections = collections.all().map { BackupCollection(it.name, it.createdAt, refs[it.id].orEmpty()) },
        )
    }

    suspend fun exportLinks(): String = library.allSaved().joinToString("\n") {
        "${it.story.title}\n${it.story.url ?: dev.uthsob.hndr.core.common.hnItemUrl(it.story.id)}\n"
    }

    /** Merges a validated backup. Existing stories/bookmarks are kept; nothing is deleted. Returns stories added. */
    suspend fun importBackup(backup: Backup): Int = db.withTransaction {
        val before = library.savedIds().toSet()
        val now = System.currentTimeMillis()
        backup.stories.forEach { s ->
            if (stories.get(s.id) == null) {
                stories.upsert(StoryEntity(s.id, s.title, s.url, domainOf(s.url), s.author, s.time, s.score, s.comments, s.type, s.text, emptyList(), fetchedAt = 0))
            }
        }
        library.insertAll(backup.stories.map { SavedStoryEntity(it.id, it.savedAt.takeIf { t -> t > 0 } ?: now, it.isRead, it.isArchived) })
        backup.collections.forEach { c ->
            val id = collections.idByName(c.name) ?: collections.insert(CollectionEntity(name = c.name, createdAt = c.createdAt.takeIf { it > 0 } ?: now))
            collections.addRefs(c.storyIds.map { CollectionStoryCrossRef(id, it) })
        }
        backup.stories.count { it.id !in before }
    }

    // ---- data management ----
    suspend fun clearDismissed() = swipes.clearDismissed()
    suspend fun clearReadingHistory() = activity.clearReading()
    suspend fun clearCache() = db.withTransaction {
        stories.clearFeeds()
        stories.deleteUnsavedMetadata()
        stories.deleteUnsaved()
    }
    suspend fun resetAll() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { db.clearAllTables() }
}


data class RemovedStories(val saved: List<SavedStoryEntity>, val refs: List<CollectionStoryCrossRef>)
