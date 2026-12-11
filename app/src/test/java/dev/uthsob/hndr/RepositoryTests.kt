package dev.uthsob.hndr

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.uthsob.hndr.core.common.HtmlBlock
import dev.uthsob.hndr.core.common.HtmlBlockParser
import dev.uthsob.hndr.core.database.HackerDeckDatabase
import dev.uthsob.hndr.data.repository.Backup
import dev.uthsob.hndr.data.repository.BackupCollection
import dev.uthsob.hndr.data.repository.BackupStory
import dev.uthsob.hndr.data.repository.DuplicateCollectionException
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.LibraryFilter
import dev.uthsob.hndr.domain.model.LibrarySort
import dev.uthsob.hndr.domain.model.SwipeDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StoryRepositoryTest {
    private val g = TestGraph()
    @After fun tearDown() = g.close()

    private suspend fun storyEntity(id: Long) = g.stories.loadStories(listOf(id)).stories.single()

    @Test fun saveSwipeWritesBookmarkAndHistoryTogether() = runTest {
        g.api.story(1)
        g.stories.recordSwipe(storyEntity(1), SwipeDirection.SAVE, Feed.TOP)
        assertTrue(g.db.libraryDao().isSaved(1))
        assertEquals(1, g.library.swipeCounts(0, Long.MAX_VALUE).first().saved)
    }

    @Test fun dismissDoesNotSaveAndIsExcludedFromFutureDecks() = runTest {
        g.api.story(1)
        g.stories.recordSwipe(storyEntity(1), SwipeDirection.DISMISS, Feed.TOP)
        assertFalse(g.db.libraryDao().isSaved(1))
        assertEquals(setOf(1L), g.stories.excludedIds(hideDismissed = true))
        assertEquals(emptySet<Long>(), g.stories.excludedIds(hideDismissed = false))
    }

    @Test fun undoReversesTheMostRecentSwipeOnly() = runTest {
        g.api.story(1); g.api.story(2)
        g.stories.recordSwipe(storyEntity(1), SwipeDirection.SAVE, Feed.TOP, at = 100)
        g.stories.recordSwipe(storyEntity(2), SwipeDirection.SAVE, Feed.BEST, at = 200)
        val undone = g.stories.undoLastSwipe()!!
        assertEquals(2L, undone.entry.storyId)
        assertEquals("Story 2", undone.story!!.title)
        assertFalse(g.db.libraryDao().isSaved(2))
        assertTrue("earlier save untouched", g.db.libraryDao().isSaved(1))
        assertEquals(setOf(1L), g.stories.excludedIds(true))
    }

    @Test fun undoKeepsBookmarkThatExistedBeforeTheSwipe() = runTest {
        g.api.story(1)
        val s = storyEntity(1)
        g.library.save(s) // saved from details screen first
        g.stories.recordSwipe(s, SwipeDirection.SAVE, Feed.TOP)
        g.stories.undoLastSwipe()
        assertTrue(g.db.libraryDao().isSaved(1))
    }

    @Test fun undoOfDismissRestoresEligibility() = runTest {
        g.api.story(1)
        g.stories.recordSwipe(storyEntity(1), SwipeDirection.DISMISS, Feed.TOP)
        g.stories.undoLastSwipe()
        assertTrue(g.stories.excludedIds(true).isEmpty())
        assertNull(g.stories.undoLastSwipe())
    }

    @Test fun duplicateSavesDoNotDuplicateBookmarks() = runTest {
        g.api.story(1)
        val s = storyEntity(1)
        g.library.save(s); g.library.save(s)
        g.stories.recordSwipe(s, SwipeDirection.SAVE, Feed.TOP)
        assertEquals(1, g.library.totalCount().first())
    }

    @Test fun loadStoriesKeepsFeedOrderAndSkipsDeleted() = runTest {
        listOf(3L, 1L, 2L).forEach { g.api.story(it) }
        g.api.items[4] = g.api.story(4).copy(deleted = true)
        val batch = g.stories.loadStories(listOf(3, 4, 1, 99, 2))
        assertEquals(listOf(3L, 1L, 2L), batch.stories.map { it.id })
        assertEquals(0, batch.failures)
    }

    @Test fun offlineFallsBackToCachedFeedAndStories() = runTest {
        g.api.feeds["topstories"] = listOf(1, 2)
        g.api.story(1); g.api.story(2)
        g.stories.feedIds(Feed.TOP)
        g.stories.loadStories(listOf(1, 2))
        g.api.offline = true
        val ids = g.stories.feedIds(Feed.TOP)
        assertTrue(ids.fromCache)
        val batch = g.stories.loadStories(ids.ids, maxAgeMs = 0) // force network, which fails
        assertEquals(listOf(1L, 2L), batch.stories.map { it.id })
    }

    @Test fun offlineWithoutCacheReportsFailures() = runTest {
        g.api.offline = true
        assertEquals(2, g.stories.loadStories(listOf(1, 2)).failures)
    }

    @Test fun refreshKeepsBookmark() = runTest {
        g.api.story(1)
        g.library.save(storyEntity(1))
        g.api.story(1, score = 999)
        g.stories.refreshStory(1)
        assertEquals(999, g.stories.story(1)!!.score)
        assertTrue("upsert must not cascade-delete the bookmark", g.db.libraryDao().isSaved(1))
    }
}

@RunWith(AndroidJUnit4::class)
class LibraryRepositoryTest {
    private val g = TestGraph()
    @After fun tearDown() = g.close()

    private suspend fun saveAll(vararg ids: Long) {
        ids.forEach { id -> g.api.story(id, title = if (id == 2L) "Rust compilers" else "Story $id") }
        g.stories.loadStories(ids.toList()).stories.forEach { g.library.save(it) }
    }

    @Test fun searchesTitleDomainAndAuthorAndEscapesWildcards() = runTest {
        saveAll(1, 2, 3)
        assertEquals(listOf(2L), g.library.library(LibraryFilter.ALL, LibrarySort.RECENT, "rust").first().map { it.story.id })
        assertEquals(listOf(3L), g.library.library(LibraryFilter.ALL, LibrarySort.RECENT, "author3").first().map { it.story.id })
        assertEquals(3, g.library.library(LibraryFilter.ALL, LibrarySort.RECENT, "example.com").first().size)
        assertTrue(g.library.library(LibraryFilter.ALL, LibrarySort.RECENT, "%").first().isEmpty())
    }

    @Test fun filtersAndSorts() = runTest {
        saveAll(1, 2, 3)
        g.library.setRead(listOf(1), true)
        g.library.setArchived(listOf(3), true)
        assertEquals(listOf(2L), g.library.library(LibraryFilter.UNREAD, LibrarySort.RECENT, "").first().map { it.story.id })
        assertEquals(listOf(1L), g.library.library(LibraryFilter.READ, LibrarySort.RECENT, "").first().map { it.story.id })
        assertEquals(listOf(3L), g.library.library(LibraryFilter.ARCHIVED, LibrarySort.RECENT, "").first().map { it.story.id })
        assertEquals(listOf(2L, 1L), g.library.library(LibraryFilter.ALL, LibrarySort.POINTS, "").first().map { it.story.id })
        assertEquals(2, g.library.totalCount().first()); assertEquals(1, g.library.unreadCount().first())
    }

    @Test fun collectionsAreManyToManyAndDeletingOneKeepsStories() = runTest {
        saveAll(1, 2)
        val a = g.library.createCollection("Systems")
        val b = g.library.createCollection("Weekend")
        g.library.addToCollection(a, listOf(1, 2)); g.library.addToCollection(b, listOf(1))
        g.library.addToCollection(a, listOf(1)) // idempotent
        assertEquals(listOf(2, 1), g.library.collections().first().sortedBy { it.collection.name }.map { it.storyCount })
        g.library.deleteCollection(a)
        assertEquals(2, g.library.totalCount().first())
        assertEquals(listOf(1L), g.library.collectionItems(b).first().map { it.story.id })
        g.library.remove(listOf(1)) // unsaving removes memberships
        assertEquals(0, g.library.collections().first().single().storyCount)
    }

    @Test(expected = DuplicateCollectionException::class) fun rejectsDuplicateNamesIgnoringCase() = runTest {
        g.library.createCollection("Startups"); g.library.createCollection("startups")
    }

    @Test fun importMergesWithoutDeleting() = runTest {
        saveAll(1)
        val added = g.library.importBackup(
            Backup(exportedAt = 0, stories = listOf(BackupStory(1, "Story 1", savedAt = 5), BackupStory(50, "Imported", "https://x.com", savedAt = 6, isRead = true)),
                collections = listOf(BackupCollection("Imported set", storyIds = listOf(50))))
        )
        assertEquals(1, added)
        assertEquals(2, g.library.totalCount().first())
        assertEquals("x.com", g.stories.story(50)!!.domain)
        assertEquals(1, g.library.collections().first().single().storyCount)
        // Round trip
        val export = g.library.exportBackup()
        assertEquals(setOf(1L, 50L), export.stories.map { it.id }.toSet())
    }

    @Test fun clearCacheKeepsSavedStories() = runTest {
        saveAll(1)
        g.api.story(2); g.stories.loadStories(listOf(2))
        g.library.clearCache()
        assertNotNull(g.stories.story(1)); assertNull(g.stories.story(2))
    }
}

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), HackerDeckDatabase::class.java)

    /** Validates the exported v1 schema matches the entities. Add a step here for every future migration. */
    @Test fun schemaV1MatchesEntities() {
        helper.createDatabase("migration-test", 1).close()
        helper.runMigrationsAndValidate("migration-test", 1, true, *HackerDeckDatabase.MIGRATIONS).close()
    }
}

@RunWith(AndroidJUnit4::class)
class HtmlBlockParserTest {
    private val parser = HtmlBlockParser(null)

    @Test fun parsesHnMarkup() {
        val blocks = parser.parse(
            "First line &#x27;quoted&#x27;<p>&gt; a quote<p>See <a href=\"https:&#x2F;&#x2F;example.com\">this</a> and <i>that</i>" +
                "<p><pre><code>fn main() {\n    println!();\n}</code></pre><p>Bad <a href=\"javascript:alert(1)\">link</a><script>x()</script>"
        )
        assertEquals("First line 'quoted'", (blocks[0] as HtmlBlock.Paragraph).text.text)
        assertEquals("a quote", (blocks[1] as HtmlBlock.Quote).text.text)
        val p = (blocks[2] as HtmlBlock.Paragraph).text
        assertEquals("See this and that", p.text)
        assertEquals(1, p.getLinkAnnotations(0, p.length).size)
        assertEquals("fn main() {\n    println!();\n}", (blocks[3] as HtmlBlock.Code).code)
        val bad = (blocks[4] as HtmlBlock.Paragraph).text
        assertEquals("Bad link", bad.text)
        assertTrue("non-web links are not clickable", bad.getLinkAnnotations(0, bad.length).isEmpty())
        assertEquals(5, blocks.size)
    }
}
