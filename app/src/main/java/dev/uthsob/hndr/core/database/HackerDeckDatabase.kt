package dev.uthsob.hndr.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Version 1 is the first shipped schema (exported to app/schemas). Future changes must add a
 * Migration in [MIGRATIONS]; destructive fallback is deliberately not enabled.
 */
@Database(
    entities = [
        StoryEntity::class, SavedStoryEntity::class, SwipeHistoryEntity::class, CollectionEntity::class,
        CollectionStoryCrossRef::class, ArticleMetadataEntity::class, ReadingHistoryEntity::class,
        DailyDeckEntity::class, FeedCacheEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class HackerDeckDatabase : RoomDatabase() {
    abstract fun storyDao(): StoryDao
    abstract fun swipeDao(): SwipeDao
    abstract fun libraryDao(): LibraryDao
    abstract fun collectionDao(): CollectionDao
    abstract fun activityDao(): ActivityDao

    companion object {
        const val NAME = "hackerdeck.db"
        val MIGRATIONS = emptyArray<androidx.room.migration.Migration>()
    }
}
