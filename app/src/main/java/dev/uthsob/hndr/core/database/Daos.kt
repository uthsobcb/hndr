package dev.uthsob.hndr.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StoryDao {
    @Upsert suspend fun upsert(story: StoryEntity)
    @Upsert suspend fun upsertAll(stories: List<StoryEntity>)
    @Query("SELECT * FROM stories WHERE id = :id") suspend fun get(id: Long): StoryEntity?
    @Query("SELECT * FROM stories WHERE id = :id") fun observe(id: Long): Flow<StoryEntity?>
    @Query("SELECT * FROM stories WHERE id IN (:ids)") suspend fun getMany(ids: List<Long>): List<StoryEntity>
    @Query("DELETE FROM stories WHERE id NOT IN (SELECT storyId FROM saved_stories)") suspend fun deleteUnsaved()

    @Upsert suspend fun upsertFeed(cache: FeedCacheEntity)
    @Query("SELECT * FROM feed_cache WHERE feed = :feed") suspend fun feed(feed: String): FeedCacheEntity?
    @Query("DELETE FROM feed_cache") suspend fun clearFeeds()

    @Query("SELECT * FROM article_metadata WHERE storyId = :id") suspend fun metadata(id: Long): ArticleMetadataEntity?
    @Query("SELECT * FROM article_metadata WHERE storyId = :id") fun observeMetadata(id: Long): Flow<ArticleMetadataEntity?>
    @Upsert suspend fun upsertMetadata(m: ArticleMetadataEntity)
    @Query("DELETE FROM article_metadata WHERE storyId NOT IN (SELECT storyId FROM saved_stories)") suspend fun deleteUnsavedMetadata()
}

@Dao
interface SwipeDao {
    @Insert suspend fun insert(entry: SwipeHistoryEntity): Long
    @Query("SELECT * FROM swipe_history ORDER BY timestamp DESC, id DESC LIMIT 1") suspend fun latest(): SwipeHistoryEntity?
    @Query("DELETE FROM swipe_history WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT DISTINCT storyId FROM swipe_history") suspend fun swipedIds(): List<Long>
    @Query("SELECT COUNT(*) FROM swipe_history") fun observeCount(): Flow<Int>
    @Query(
        "SELECT COALESCE(SUM(direction = 'SAVE'), 0) AS saved, COALESCE(SUM(direction = 'DISMISS'), 0) AS skipped " +
            "FROM swipe_history WHERE timestamp >= :since AND timestamp < :until"
    )
    fun countsBetween(since: Long, until: Long): Flow<SwipeCounts>
    @Query("SELECT timestamp, direction FROM swipe_history WHERE timestamp >= :since ORDER BY timestamp")
    fun eventsSince(since: Long): Flow<List<SwipeEvent>>
    @Query(
        "SELECT s.* FROM stories s JOIN (SELECT storyId, MAX(timestamp) AS t FROM swipe_history WHERE direction = 'DISMISS' GROUP BY storyId) d " +
            "ON d.storyId = s.id WHERE s.id NOT IN (SELECT storyId FROM saved_stories) ORDER BY d.t DESC"
    )
    fun dismissedStories(): Flow<List<StoryEntity>>
    @Query("DELETE FROM swipe_history WHERE direction = 'DISMISS'") suspend fun clearDismissed()
    @Query("DELETE FROM swipe_history WHERE direction = 'DISMISS' AND storyId = :id") suspend fun undismiss(id: Long)
    @Query("DELETE FROM swipe_history") suspend fun clear()
}

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(saved: SavedStoryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(saved: List<SavedStoryEntity>)
    @Query("DELETE FROM saved_stories WHERE storyId IN (:ids)") suspend fun delete(ids: List<Long>)
    @Query("SELECT * FROM saved_stories WHERE storyId IN (:ids)") suspend fun byIds(ids: List<Long>): List<SavedStoryEntity>
    @Query("SELECT EXISTS(SELECT 1 FROM saved_stories WHERE storyId = :id)") suspend fun isSaved(id: Long): Boolean
    @Query("SELECT * FROM saved_stories WHERE storyId = :id") fun observe(id: Long): Flow<SavedStoryEntity?>
    @Query("SELECT storyId FROM saved_stories") suspend fun savedIds(): List<Long>
    @Query("UPDATE saved_stories SET isRead = :read WHERE storyId IN (:ids)") suspend fun setRead(ids: List<Long>, read: Boolean)
    @Query("UPDATE saved_stories SET isArchived = :archived WHERE storyId IN (:ids)") suspend fun setArchived(ids: List<Long>, archived: Boolean)
    @Query("UPDATE saved_stories SET lastOpenedAt = :at WHERE storyId = :id") suspend fun touch(id: Long, at: Long)

    @Query(
        """SELECT s.*, v.savedAt, v.isRead, v.isArchived, m.imageUrl AS imageUrl, m.faviconUrl AS faviconUrl
        FROM saved_stories v JOIN stories s ON s.id = v.storyId LEFT JOIN article_metadata m ON m.storyId = s.id
        WHERE ((:filter = 0 AND v.isArchived = 0) OR (:filter = 1 AND v.isRead = 0 AND v.isArchived = 0)
            OR (:filter = 2 AND v.isRead = 1 AND v.isArchived = 0) OR (:filter = 3 AND v.isArchived = 1))
          AND (:query = '' OR s.title LIKE '%' || :query || '%' ESCAPE '\'
            OR s.domain LIKE '%' || :query || '%' ESCAPE '\' OR s.author LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY CASE WHEN :sort = 0 THEN v.savedAt END DESC, CASE WHEN :sort = 1 THEN v.savedAt END ASC,
            CASE WHEN :sort = 2 THEN s.score END DESC, CASE WHEN :sort = 3 THEN s.comments END DESC,
            CASE WHEN :sort = 4 THEN s.time END DESC, v.savedAt DESC"""
    )
    fun library(filter: Int, sort: Int, query: String): Flow<List<LibraryItem>>

    @Query(
        """SELECT s.*, v.savedAt, v.isRead, v.isArchived, m.imageUrl AS imageUrl, m.faviconUrl AS faviconUrl
        FROM collection_stories c JOIN saved_stories v ON v.storyId = c.storyId JOIN stories s ON s.id = v.storyId
        LEFT JOIN article_metadata m ON m.storyId = s.id WHERE c.collectionId = :collectionId ORDER BY v.savedAt DESC"""
    )
    fun collectionItems(collectionId: Long): Flow<List<LibraryItem>>

    @Query(
        """SELECT s.*, v.savedAt, v.isRead, v.isArchived, m.imageUrl AS imageUrl, m.faviconUrl AS faviconUrl
        FROM saved_stories v JOIN stories s ON s.id = v.storyId LEFT JOIN article_metadata m ON m.storyId = s.id ORDER BY v.savedAt"""
    )
    suspend fun allSaved(): List<LibraryItem>

    @Query("SELECT COUNT(*) FROM saved_stories WHERE isArchived = 0") fun observeTotal(): Flow<Int>
    @Query("SELECT COUNT(*) FROM saved_stories WHERE isArchived = 0 AND isRead = 0") fun observeUnread(): Flow<Int>
    @Query("SELECT COUNT(*) FROM saved_stories WHERE isRead = 1") fun observeReadCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM saved_stories") fun observeSavedCount(): Flow<Int>
    @Query(
        "SELECT s.domain AS domain, COUNT(*) AS count FROM saved_stories v JOIN stories s ON s.id = v.storyId " +
            "WHERE s.domain IS NOT NULL GROUP BY s.domain ORDER BY count DESC, s.domain LIMIT :limit"
    )
    fun topDomains(limit: Int): Flow<List<DomainCount>>
}

@Dao
interface CollectionDao {
    @Query(
        "SELECT c.*, COUNT(cs.storyId) AS storyCount FROM collections c LEFT JOIN collection_stories cs ON cs.collectionId = c.id " +
            "GROUP BY c.id ORDER BY c.name COLLATE NOCASE"
    )
    fun observeAll(): Flow<List<CollectionWithCount>>
    @Query("SELECT * FROM collections") suspend fun all(): List<CollectionEntity>
    @Query("SELECT * FROM collections WHERE id = :id") fun observe(id: Long): Flow<CollectionEntity?>
    @Query("SELECT * FROM collection_stories") suspend fun allRefs(): List<CollectionStoryCrossRef>
    @Query("SELECT * FROM collection_stories WHERE storyId IN (:ids)") suspend fun refsFor(ids: List<Long>): List<CollectionStoryCrossRef>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(c: CollectionEntity): Long
    @Query("SELECT id FROM collections WHERE name = :name COLLATE NOCASE") suspend fun idByName(name: String): Long?
    @Query("UPDATE collections SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM collections WHERE id = :id") suspend fun delete(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addRefs(refs: List<CollectionStoryCrossRef>)
    @Query("DELETE FROM collection_stories WHERE collectionId = :collectionId AND storyId IN (:storyIds)")
    suspend fun removeRefs(collectionId: Long, storyIds: List<Long>)
    @Query("SELECT collectionId FROM collection_stories WHERE storyId = :storyId") fun collectionIdsFor(storyId: Long): Flow<List<Long>>
}

@Dao
interface ActivityDao {
    @Insert suspend fun insertReading(entry: ReadingHistoryEntity): Long
    @Query("UPDATE reading_history SET completed = 1 WHERE id = :id") suspend fun markCompleted(id: Long)
    @Query(
        "SELECT s.*, MAX(r.openedAt) AS openedAt FROM reading_history r JOIN stories s ON s.id = r.storyId " +
            "GROUP BY r.storyId ORDER BY openedAt DESC LIMIT :limit"
    )
    fun recentlyViewed(limit: Int): Flow<List<RecentlyViewed>>
    @Query("DELETE FROM reading_history") suspend fun clearReading()

    @Query("SELECT * FROM daily_decks WHERE date = :date") fun observeDeck(date: String): Flow<DailyDeckEntity?>
    @Query("SELECT * FROM daily_decks WHERE date = :date") suspend fun deck(date: String): DailyDeckEntity?
    @Upsert suspend fun upsertDeck(deck: DailyDeckEntity)
}
