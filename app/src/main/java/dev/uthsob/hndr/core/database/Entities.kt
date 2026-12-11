package dev.uthsob.hndr.core.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val url: String?,
    val domain: String?,
    val author: String?,
    /** Epoch seconds, as HN reports it. */
    val time: Long,
    val score: Int,
    val comments: Int,
    /** story, job or poll. */
    val type: String,
    /** Raw HN HTML; render through HtmlText only. */
    val text: String?,
    val kids: List<Long>,
    val fetchedAt: Long,
) {
    val isTextOnly get() = url == null
}

@Entity(
    tableName = "saved_stories",
    foreignKeys = [ForeignKey(StoryEntity::class, ["id"], ["storyId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("savedAt")],
)
data class SavedStoryEntity(
    @PrimaryKey val storyId: Long,
    val savedAt: Long,
    val isRead: Boolean = false,
    val isArchived: Boolean = false,
    val lastOpenedAt: Long? = null,
)

/** No FK to stories: history must survive "clear cached content". */
@Entity(tableName = "swipe_history", indices = [Index("storyId"), Index("timestamp")])
data class SwipeHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val direction: String,
    val feed: String,
    val timestamp: Long,
    /** Undo of a SAVE leaves the bookmark alone when the story was already saved before the swipe. */
    val wasSavedBefore: Boolean,
)

@Entity(tableName = "collections", indices = [Index(value = ["name"], unique = true)])
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "collection_stories",
    primaryKeys = ["collectionId", "storyId"],
    foreignKeys = [
        ForeignKey(CollectionEntity::class, ["id"], ["collectionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SavedStoryEntity::class, ["storyId"], ["storyId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("storyId")],
)
data class CollectionStoryCrossRef(val collectionId: Long, val storyId: Long)

@Entity(tableName = "article_metadata")
data class ArticleMetadataEntity(
    @PrimaryKey val storyId: Long,
    val description: String?,
    val imageUrl: String?,
    val faviconUrl: String?,
    val fetchedAt: Long,
    /** false = fetch failed; kept so we don't retry on every card. */
    val success: Boolean,
)

@Entity(tableName = "reading_history", indices = [Index("storyId"), Index("openedAt")])
data class ReadingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val openedAt: Long,
    /** Set only when the reader actually reached the end of extracted article content. */
    val completed: Boolean = false,
)

@Entity(tableName = "daily_decks")
data class DailyDeckEntity(
    /** ISO local date, e.g. 2026-12-11, in the device's zone. */
    @PrimaryKey val date: String,
    val size: Int,
    val continuedUnlimited: Boolean = false,
)

@Entity(tableName = "feed_cache")
data class FeedCacheEntity(
    @PrimaryKey val feed: String,
    val ids: List<Long>,
    val fetchedAt: Long,
)

// ---- query projections ----

data class LibraryItem(
    @Embedded val story: StoryEntity,
    val savedAt: Long,
    val isRead: Boolean,
    val isArchived: Boolean,
    val imageUrl: String?,
    val faviconUrl: String?,
)

data class CollectionWithCount(
    @Embedded val collection: CollectionEntity,
    @ColumnInfo(name = "storyCount") val storyCount: Int,
)

data class SwipeCounts(val saved: Int, val skipped: Int)

data class SwipeEvent(val timestamp: Long, val direction: String)

data class DomainCount(val domain: String, val count: Int)

data class RecentlyViewed(@Embedded val story: StoryEntity, val openedAt: Long)

class Converters {
    @TypeConverter
    fun fromIds(ids: List<Long>): String = ids.joinToString(",")

    @TypeConverter
    fun toIds(raw: String): List<Long> = if (raw.isEmpty()) emptyList() else raw.split(',').mapNotNull { it.toLongOrNull() }
}
