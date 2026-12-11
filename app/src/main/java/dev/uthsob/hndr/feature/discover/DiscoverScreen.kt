package dev.uthsob.hndr.feature.discover

import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import dev.uthsob.hndr.core.designsystem.LocalSettings
import dev.uthsob.hndr.core.designsystem.ConfettiBurst
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.uthsob.hndr.core.designsystem.EmptyState
import dev.uthsob.hndr.core.designsystem.ErrorState
import dev.uthsob.hndr.core.designsystem.LoadingSkeleton
import dev.uthsob.hndr.core.designsystem.OfflineBanner
import dev.uthsob.hndr.core.designsystem.rememberHaptics
import dev.uthsob.hndr.core.designsystem.toast
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.domain.model.DailyDeckStatus
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.SwipeDirection
import kotlinx.coroutines.launch

@Composable
fun DiscoverScreen(
    snackbar: SnackbarHostState,
    onOpenStory: (Long) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenDismissed: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val daily by viewModel.daily.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val stackState = rememberCardStackState()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            when (e) {
                is DiscoverEvent.Swiped -> {
                    if (e.direction == SwipeDirection.SAVE) haptics.confirm() else haptics.tick()
                    launch {
                        val save = e.direction == SwipeDirection.SAVE
                        val r = snackbar.toast(
                            "${if (save) "Saved" else "Skipped"} · ${e.title}",
                            icon = if (save) Icons.Outlined.BookmarkAdded else Icons.Outlined.Close,
                            actionLabel = "Undo", duration = SnackbarDuration.Short,
                        )
                        if (r == SnackbarResult.ActionPerformed) viewModel.undo()
                    }
                }
                is DiscoverEvent.Undone -> launch { snackbar.toast("Restored · ${e.title}", icon = Icons.AutoMirrored.Outlined.Undo) }
                is DiscoverEvent.Message -> launch { snackbar.toast(e.text) }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        DiscoverHeader(daily, state.loadingMore || state.loading, onRefresh = viewModel::refresh)
        FeedCategorySelector(state.feed, onSelect = viewModel::selectFeed)
        OfflineBanner(!online || state.fromCache, message = if (!online) "Offline — showing cached stories" else "Showing cached feed — couldn't refresh")

        val dailyStatus = daily
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            when {
                dailyStatus?.isComplete == true -> DailyDeckComplete(dailyStatus, onContinue = viewModel::continueDailyDeck, onOpenLibrary = onOpenLibrary)
                state.loading && state.deck.isEmpty() -> CardSkeleton()
                state.error != null && state.deck.isEmpty() -> ErrorState(state.error!!, onRetry = viewModel::refresh, title = "Couldn't load stories")
                state.deck.isEmpty() -> CaughtUp(state.feed, viewModel::refresh, viewModel::selectFeed, onOpenDismissed, onOpenLibrary)
                else -> StoryCardStack(
                    stories = state.deck,
                    metadata = state.metadata,
                    state = stackState,
                    restored = state.restored,
                    onSwiped = { story, dir ->
                        if (dir == SwipeDir.UP) { haptics.tick(); onOpenStory(story.id) } else viewModel.onSwiped(story, dir)
                    },
                    onOpen = { onOpenStory(it.id) },
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxSize(),
                )
            }
        }
        if (dailyStatus?.isComplete != true) {
            SwipeActionBar(
                onSkip = { scope.launch { stackState.swipe(SwipeDir.LEFT) } },
                onUndo = viewModel::undo,
                onSave = { scope.launch { stackState.swipe(SwipeDir.RIGHT) } },
                canUndo = state.canUndo,
                enabled = state.deck.isNotEmpty(),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun DiscoverHeader(daily: DailyDeckStatus?, busy: Boolean, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append("HN")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("DR") }
            },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f).semantics { heading(); contentDescription = "HNDR" },
        )
        if (daily != null) DailyDeckProgress(daily)
        IconButton(onClick = onRefresh, enabled = !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Outlined.Refresh, contentDescription = "Refresh feed")
        }
    }
}

@Composable
fun DailyDeckProgress(daily: DailyDeckStatus, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(daily.progress, label = "daily")
    val label = if (daily.unlimited || daily.continued) "${daily.swipedToday} today" else "${daily.swipedToday} / ${daily.size}"
    val description = if (daily.unlimited || daily.continued) "${daily.swipedToday} stories discovered today"
    else "Daily deck: ${daily.swipedToday} of ${daily.size} stories, ${daily.remaining} remaining"
    Column(modifier.padding(end = 4.dp).semantics(mergeDescendants = true) { contentDescription = description }, horizontalAlignment = Alignment.End) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!daily.unlimited && !daily.continued) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { progress }, modifier = Modifier.size(width = 64.dp, height = 3.dp),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, drawStopIndicator = {}, gapSize = 0.dp,
            )
        }
    }
}

@Composable
fun FeedCategorySelector(selected: Feed, onSelect: (Feed) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Feed.entries) { feed ->
            FilterChip(
                selected = feed == selected,
                onClick = { onSelect(feed) },
                label = { Text(feed.label) },
                shape = MaterialTheme.shapes.small,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                    selectedLabelColor = MaterialTheme.colorScheme.surface,
                ),
                border = FilterChipDefaults.filterChipBorder(true, feed == selected, borderColor = MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

@Composable
private fun CardSkeleton() {
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize(),
    ) {
        Column(Modifier.padding(24.dp)) {
            LoadingSkeleton(Modifier.fillMaxWidth(0.4f), lines = 1, lineHeight = 12.dp)
            Spacer(Modifier.height(36.dp))
            LoadingSkeleton(lines = 3, lineHeight = 26.dp)
            Spacer(Modifier.height(24.dp))
            LoadingSkeleton(lines = 4, lineHeight = 12.dp)
        }
    }
}

@Composable
private fun CaughtUp(feed: Feed, onRefresh: () -> Unit, onSelectFeed: (Feed) -> Unit, onOpenDismissed: () -> Unit, onOpenLibrary: () -> Unit) {
    EmptyState(
        title = "You're all caught up.",
        body = "There are no unseen stories left in ${feed.label}. Refresh later, or look somewhere else.",
    ) {
        Button(onClick = onRefresh) { Text("Refresh feed") }
        val next = Feed.entries[(feed.ordinal + 1) % Feed.entries.size]
        OutlinedButton(onClick = { onSelectFeed(next) }) { Text("Try ${next.label}") }
        TextButton(onClick = onOpenDismissed) { Text("Review dismissed stories") }
        TextButton(onClick = onOpenLibrary) { Text("Open your library") }
    }
}

@Composable
private fun DailyDeckComplete(daily: DailyDeckStatus, onContinue: () -> Unit, onOpenLibrary: () -> Unit) {
    val reduced = LocalSettings.current.reducedMotion
    val haptics = rememberHaptics()
    val countUp = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { haptics.confirm(); countUp.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    fun counted(n: Int) = "${(n * countUp.value).roundToInt()}"
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    if (!reduced) ConfettiBurst()
    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("TODAY'S DECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("That's your ${daily.size} for today.", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() },
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            Stat(counted(daily.savedToday), "saved")
            Stat(counted(daily.skippedToday), "skipped")
            Stat(counted(daily.swipedToday), "seen")
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "A new deck arrives tomorrow. Your saved stories are waiting in the library.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpenLibrary) { Text("Read what you saved") }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onContinue) { Text("Keep discovering today") }
    }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

