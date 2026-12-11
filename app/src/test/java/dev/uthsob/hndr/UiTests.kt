package dev.uthsob.hndr

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.uthsob.hndr.core.designsystem.HackerDeckTheme
import dev.uthsob.hndr.core.network.ConnectivityMonitor
import dev.uthsob.hndr.data.remote.HnItemDto
import dev.uthsob.hndr.domain.model.Settings
import dev.uthsob.hndr.domain.model.ThemeMode
import dev.uthsob.hndr.feature.comments.CommentItem
import dev.uthsob.hndr.feature.comments.CommentRow
import dev.uthsob.hndr.feature.comments.CommentTree
import dev.uthsob.hndr.feature.discover.DiscoverScreen
import dev.uthsob.hndr.feature.discover.DiscoverViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Drives the real Discover screen + ViewModel + Room repositories against a fake HN API,
 * so these check database effects of gestures, not just callbacks.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DiscoverUiTest {
    @get:Rule val rule = createComposeRule()
    private val g = TestGraph()
    private var opened: Long? = null
    private val vms = mutableListOf<DiscoverViewModel>()

    // Stop the ViewModels' coroutines first, so none of them touches the database after it's closed.
    @After fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        g.close()
    }

    private fun launch(vararg ids: Long, feed: String = "topstories"): DiscoverViewModel {
        g.api.feeds[feed] = ids.toList()
        ids.forEach { g.api.story(it, title = "Headline $it", url = null) }
        runBlocking { g.settings.update { it.copy(dailyDeckSize = 0, haptics = false, fetchMetadata = false, reducedMotion = true) } }
        val vm = DiscoverViewModel(g.stories, g.library, g.settings, ConnectivityMonitor(g.context)).also(vms::add)
        rule.setContent {
            HackerDeckTheme(Settings(reducedMotion = true, haptics = false)) {
                DiscoverScreen(SnackbarHostState(), onOpenStory = { opened = it }, onOpenLibrary = {}, onOpenDismissed = {}, viewModel = vm)
            }
        }
        rule.awaitCondition { rule.onAllNodesWithTag("swipe_card").fetchSemanticsNodes().isNotEmpty() }
        return vm
    }

    private fun isSaved(id: Long) = runBlocking { g.db.libraryDao().isSaved(id) }
    private fun excluded() = runBlocking { g.stories.excludedIds(true) }
    private fun waitFor(condition: () -> Boolean) = rule.awaitCondition { rule.mainClock.advanceTimeBy(100); condition() }

    @Test fun swipeRightSavesTheStory() {
        launch(1, 2)
        rule.onNodeWithText("Headline 1").assertIsDisplayed()
        rule.onNodeWithTag("swipe_card").performTouchInput { swipeRight(durationMillis = 200) }
        waitFor { isSaved(1) }
        rule.onNodeWithText("Headline 2").assertIsDisplayed()
    }

    @Test fun shortDragSnapsBackWithoutAnyAction() {
        launch(1, 2)
        rule.onNodeWithTag("swipe_card").performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(60f, 0f)); moveBy(androidx.compose.ui.geometry.Offset(40f, 0f)); up()
        }
        rule.awaitCondition { true }
        repeat(20) { rule.mainClock.advanceTimeBy(50); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        assertFalse(isSaved(1))
        assertTrue(excluded().isEmpty())
        rule.onNodeWithText("Headline 1").assertIsDisplayed()
    }

    @Test fun swipeLeftDismissesWithoutSaving() {
        launch(1, 2)
        rule.onNodeWithTag("swipe_card").performTouchInput { swipeLeft(durationMillis = 200) }
        waitFor { 1L in excluded() }
        assertFalse(isSaved(1))
    }

    @Test fun swipeUpOpensDetailsWithoutDismissing() {
        launch(1, 2)
        rule.onNodeWithTag("swipe_card").performTouchInput { swipeUp(durationMillis = 200) }
        waitFor { opened == 1L }
        assertTrue(excluded().isEmpty())
        rule.onNodeWithText("Headline 1").assertIsDisplayed()
    }

    @Test fun actionButtonsMatchGesturesAndUndoRestoresTheCard() {
        launch(1, 2, 3)
        rule.onNodeWithContentDescription("Save").performClick()
        waitFor { isSaved(1) }
        rule.onNodeWithContentDescription("Skip").performClick()
        waitFor { 2L in excluded() }
        rule.onNodeWithText("Headline 3").assertIsDisplayed()

        rule.onNodeWithContentDescription("Undo last swipe").performClick()
        waitFor { 2L !in excluded() }
        rule.onNodeWithText("Headline 2").assertIsDisplayed()
        assertTrue("undoing the skip leaves the earlier save alone", isSaved(1))

        rule.onNodeWithContentDescription("Undo last swipe").performClick()
        waitFor { !isSaved(1) }
        rule.onNodeWithText("Headline 1").assertIsDisplayed()
    }

    @Test fun switchingFeedsRespectsSwipeHistory() {
        g.api.feeds["beststories"] = listOf(1, 4)
        g.api.story(4, title = "Headline 4", url = null)
        val vm = launch(1, 2)
        rule.onNodeWithContentDescription("Skip").performClick()
        waitFor { 1L in excluded() }
        vm.selectFeed(dev.uthsob.hndr.domain.model.Feed.BEST)
        rule.awaitCondition { rule.onAllNodesWithText("Headline 4").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Headline 1").assertCountEquals(0)
    }

    @Test fun emptyFeedShowsCaughtUp() {
        g.api.feeds["topstories"] = emptyList()
        runBlocking { g.settings.update { it.copy(dailyDeckSize = 0) } }
        val vm = DiscoverViewModel(g.stories, g.library, g.settings, ConnectivityMonitor(g.context)).also(vms::add)
        rule.setContent { HackerDeckTheme { DiscoverScreen(SnackbarHostState(), {}, {}, {}, vm) } }
        rule.awaitCondition { rule.onAllNodesWithText("You're all caught up.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Review dismissed stories").assertExists()
    }

    @Test fun networkErrorShowsRetry() {
        g.api.offline = true
        val vm = DiscoverViewModel(g.stories, g.library, g.settings, ConnectivityMonitor(g.context)).also(vms::add)
        rule.setContent { HackerDeckTheme { DiscoverScreen(SnackbarHostState(), {}, {}, {}, vm) } }
        rule.awaitCondition { rule.onAllNodesWithText("Couldn't load stories").fetchSemanticsNodes().isNotEmpty() }
        g.api.offline = false
        g.api.feeds["topstories"] = listOf(7); g.api.story(7, title = "Headline 7", url = null)
        rule.onNodeWithText("Try again").performClick()
        rule.awaitCondition { rule.onAllNodesWithText("Headline 7").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun savedStoriesSurviveRestart() {
        launch(1)
        rule.onNodeWithContentDescription("Save").performClick()
        waitFor { isSaved(1) }
        // A fresh repository over the same database, as after a process restart.
        val again = dev.uthsob.hndr.data.repository.LibraryRepository(g.db)
        assertEquals(1, runBlocking { again.totalCount().first() })
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithText(text: String) =
    onAllNodes(androidx.compose.ui.test.hasText(text))

/**
 * Robolectric runs a paused main looper: Room/DataStore continuations posted to Main only run when
 * it's idled, which Compose's own waitUntil doesn't do reliably. Pump both looper and frame clock.
 */
fun androidx.compose.ui.test.junit4.ComposeContentTestRule.awaitCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < end) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        mainClock.advanceTimeBy(32)
        if (condition()) return
        Thread.sleep(10)
    }
    throw AssertionError("Condition not met within $timeoutMs ms")
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CommentAndThemeUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun commentsCollapseAndExpand() {
        var tree = CommentTree(1, listOf(10)).applyResults(1, listOf(10L to Result.success(HnItemDto(10, type = "comment", by = "alice", text = "Parent text", kids = listOf(20)))))
        tree = tree.applyResults(10, listOf(20L to Result.success(HnItemDto(20, type = "comment", by = "bob", text = "Reply text"))))
        val state = androidx.compose.runtime.mutableStateOf(tree)
        rule.setContent {
            HackerDeckTheme {
                androidx.compose.foundation.layout.Column {
                    state.value.rows().forEach { row ->
                        if (row is CommentRow.Comment) CommentItem(row, "alice", onToggle = { state.value = state.value.toggle(row.node.id) }, onOpenUser = {})
                    }
                }
            }
        }
        rule.onNodeWithText("Reply text").assertIsDisplayed()
        rule.onNodeWithText("Parent text").performClick()
        rule.onAllNodesWithText("Reply text").assertCountEquals(0)
        rule.onNodeWithText("  ·  +1 hidden").assertIsDisplayed()
        rule.onNodeWithText("alice").performClick()
        rule.onNodeWithText("Reply text").assertIsDisplayed()
    }

    @Test fun themeSwitchingChangesColors() {
        val mode = androidx.compose.runtime.mutableStateOf(ThemeMode.LIGHT)
        var background = Color.Unspecified
        rule.setContent {
            HackerDeckTheme(Settings(themeMode = mode.value)) {
                background = MaterialTheme.colorScheme.background
                Text("x")
            }
        }
        rule.runOnIdle { assertEquals(Color(0xFFF8F7F4), background) }
        mode.value = ThemeMode.DARK
        rule.runOnIdle { assertEquals(Color(0xFF101010), background) }
    }

}
