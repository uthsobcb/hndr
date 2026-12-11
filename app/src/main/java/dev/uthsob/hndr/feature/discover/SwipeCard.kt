package dev.uthsob.hndr.feature.discover

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import dev.uthsob.hndr.core.common.HtmlBlockParser
import dev.uthsob.hndr.core.common.readingMinutes
import dev.uthsob.hndr.core.database.ArticleMetadataEntity
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.core.designsystem.fluidBackground
import dev.uthsob.hndr.core.designsystem.isSurfaceDark
import dev.uthsob.hndr.core.designsystem.rememberFluidPhase
import dev.uthsob.hndr.core.designsystem.rememberHaptics
import dev.uthsob.hndr.core.designsystem.DomainIdentity
import dev.uthsob.hndr.core.designsystem.HackerDeckTheme
import dev.uthsob.hndr.core.designsystem.LocalHackerDeckColors
import dev.uthsob.hndr.core.designsystem.LocalSettings
import dev.uthsob.hndr.core.designsystem.Pill
import dev.uthsob.hndr.core.designsystem.StoryMetadataRow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

enum class SwipeDir { LEFT, RIGHT, UP }

/** Per-card gesture/animation state. [exiting] locks the card so a swipe can only complete once. */
@Stable
class SwipeCardState {
    val offset = Animatable(Offset.Zero, Offset.VectorConverter, Offset(0.5f, 0.5f))
    var exiting by mutableStateOf(false)
        private set
    var size by mutableStateOf(IntSize.Zero)

    /** Animates off-screen and then reports. No-op if already leaving. */
    suspend fun fling(dir: SwipeDir, velocity: Offset, reducedMotion: Boolean, onDone: (SwipeDir) -> Unit) {
        if (exiting) return
        exiting = true
        val w = max(size.width, 1).toFloat()
        val sign = if (dir == SwipeDir.RIGHT) 1f else -1f
        val target = Offset(sign * w * 1.5f, offset.value.y + velocity.y * 0.08f)
        val speed = max(abs(velocity.x), 2600f)
        val ms = if (reducedMotion) 90 else ((abs(target.x - offset.value.x) / speed) * 1000).toInt().coerceIn(140, 300)
        offset.animateTo(target, tween(ms, easing = FastOutLinearInEasing))
        onDone(dir)
    }

    suspend fun settle(velocity: Offset, reducedMotion: Boolean) {
        offset.animateTo(
            Offset.Zero,
            if (reducedMotion) tween(120) else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
            initialVelocity = if (reducedMotion) Offset.Zero else velocity,
        )
    }
}

/** Lets the action buttons drive the same animation path as a gesture. */
@Stable
class CardStackState {
    internal var top: SwipeCardState? = null
    internal var onTopSwiped: ((SwipeDir) -> Unit)? = null
    internal var reducedMotion = false
    val isBusy get() = top?.exiting == true

    suspend fun swipe(dir: SwipeDir) {
        val card = top ?: return
        val done = onTopSwiped ?: return
        card.fling(dir, Offset.Zero, reducedMotion, done)
    }
}

@Composable
fun rememberCardStackState() = remember { CardStackState() }

/**
 * Active card plus two previews. Previews scale/lift toward the front as the top card is dragged.
 * [restored] (id to direction) animates an undone card back in from the side it left.
 */
@Composable
fun StoryCardStack(
    stories: List<StoryEntity>,
    metadata: Map<Long, ArticleMetadataEntity>,
    state: CardStackState,
    onSwiped: (StoryEntity, SwipeDir) -> Unit,
    onOpen: (StoryEntity) -> Unit,
    modifier: Modifier = Modifier,
    restored: Pair<Long, SwipeDir>? = null,
) {
    val settings = LocalSettings.current
    val threshold = settings.swipeSensitivity.thresholdFraction
    state.reducedMotion = settings.reducedMotion
    BoxWithConstraints(modifier) {
        val visible = stories.take(3)
        val topState = visible.firstOrNull()?.let { story -> key(story.id) { remember { SwipeCardState() } } }
        val currentOnSwiped by rememberUpdatedState(onSwiped)
        val topStory = visible.firstOrNull()
        SideEffect {
            state.top = topState
            state.onTopSwiped = topStory?.let { s -> { dir: SwipeDir -> currentOnSwiped(s, dir) } }
        }
        val widthPx = constraints.maxWidth.toFloat()
        val dragProgress = topState?.let { (abs(it.offset.value.x) / (widthPx * threshold)).coerceIn(0f, 1f) } ?: 0f

        visible.asReversed().forEachIndexed { reversedIndex, story ->
            val depth = visible.size - 1 - reversedIndex
            key(story.id) {
                if (depth == 0 && topState != null) {
                    StorySwipeCard(
                        story = story,
                        metadata = metadata[story.id],
                        cardState = topState,
                        thresholdFraction = threshold,
                        onSwiped = { dir -> currentOnSwiped(story, dir) },
                        onOpen = { onOpen(story) },
                        enterFrom = restored?.takeIf { it.first == story.id }?.second,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // ponytail: depth-1 eases toward the front as the user drags; depth-2 stays put.
                    val d = if (depth == 1) depth - dragProgress else depth.toFloat()
                    StoryCardContent(
                        story, metadata[story.id],
                        Modifier.fillMaxSize()
                            .graphicsLayer {
                                val s = 1f - 0.05f * d
                                scaleX = s; scaleY = s
                                translationY = 16.dp.toPx() * d
                                alpha = if (depth == 2) 0.7f else 1f
                            }
                            .clearAndSetSemantics { },
                        elevated = false,
                    )
                }
            }
        }
    }
}

@Composable
fun StorySwipeCard(
    story: StoryEntity,
    metadata: ArticleMetadataEntity?,
    cardState: SwipeCardState,
    thresholdFraction: Float,
    onSwiped: (SwipeDir) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    enterFrom: SwipeDir? = null,
) {
    val scope = rememberCoroutineScope()
    val reduced = LocalSettings.current.reducedMotion
    val density = LocalDensity.current
    val latestOnSwiped by rememberUpdatedState(onSwiped)
    val latestOnOpen by rememberUpdatedState(onOpen)
    val flingVelocity = with(density) { 1100.dp.toPx() }
    val threshold by rememberUpdatedState(thresholdFraction)
    val reducedNow by rememberUpdatedState(reduced)

    LaunchedEffect(Unit) {
        if (enterFrom != null && enterFrom != SwipeDir.UP) {
            val w = with(density) { 420.dp.toPx() }
            cardState.offset.snapTo(Offset(if (enterFrom == SwipeDir.RIGHT) w else -w, 0f))
            cardState.settle(Offset.Zero, reduced)
        }
    }

    val offset = cardState.offset.value
    val w = max(cardState.size.width, 1).toFloat()
    val h = max(cardState.size.height, 1).toFloat()
    val xProgress = (offset.x / (w * thresholdFraction)).coerceIn(-1f, 1f)
    val upProgress = (-offset.y / (h * thresholdFraction)).coerceIn(0f, 1f).takeIf { abs(offset.y) > abs(offset.x) } ?: 0f

    // A tick each time the drag crosses the release point, so you can feel that letting go will count.
    val haptics = rememberHaptics()
    val armed = !cardState.exiting && (abs(xProgress) >= 1f || upProgress >= 1f)
    LaunchedEffect(armed) { if (armed) haptics.tick() }

    val a11ySave = remember { CustomAccessibilityAction("Save to library") { scope.launch { cardState.fling(SwipeDir.RIGHT, Offset.Zero, true, latestOnSwiped) }; true } }
    val a11ySkip = remember { CustomAccessibilityAction("Skip story") { scope.launch { cardState.fling(SwipeDir.LEFT, Offset.Zero, true, latestOnSwiped) }; true } }

    Box(
        modifier
            .testTag("swipe_card")
            .onSizeChanged { cardState.size = it }
            .graphicsLayer {
                translationX = offset.x
                translationY = offset.y
                rotationZ = if (reduced) 0f else (offset.x / w) * 14f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.2f)
            }
            .semantics {
                customActions = listOf(a11ySave, a11ySkip)
                onClick("Open story details") { latestOnOpen(); true }
            }
            .pointerInput(story.id) {
                val tracker = VelocityTracker()
                var drag = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        drag = cardState.offset.value
                        scope.launch { cardState.offset.stop() }
                    },
                    onDragCancel = { scope.launch { cardState.settle(Offset.Zero, reducedNow) } },
                    onDragEnd = {
                        if (cardState.exiting) return@detectDragGestures
                        // Measured size is read here, at release; the gesture block outlives early compositions.
                        val w = cardState.size.width.toFloat().coerceAtLeast(1f)
                        val h = cardState.size.height.toFloat().coerceAtLeast(1f)
                        val thresholdFraction = threshold
                        val reduced = reducedNow
                        val v = tracker.calculateVelocity().let { Offset(it.x, it.y) }
                        val pos = cardState.offset.value
                        val horizontal = abs(pos.x) >= abs(pos.y) * 0.8f
                        val passedX = abs(pos.x) > w * thresholdFraction
                        // A fast flick counts only if the card has already travelled a little in that direction.
                        val flickX = abs(v.x) > flingVelocity && abs(pos.x) > w * 0.08f && (v.x > 0) == (pos.x > 0)
                        val passedUp = -pos.y > h * thresholdFraction * 0.8f || (v.y < -flingVelocity && -pos.y > h * 0.06f)
                        scope.launch {
                            when {
                                horizontal && (passedX || flickX) ->
                                    cardState.fling(if (pos.x > 0) SwipeDir.RIGHT else SwipeDir.LEFT, v, reduced, latestOnSwiped)
                                !horizontal && passedUp -> {
                                    latestOnSwiped(SwipeDir.UP)
                                    cardState.settle(Offset.Zero, reduced)
                                }
                                else -> cardState.settle(v, reduced)
                            }
                        }
                    },
                ) { change, amount ->
                    if (cardState.exiting) return@detectDragGestures
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    // Downward drags meet resistance: there's no "down" action.
                    val dy = if (drag.y + amount.y > 0) amount.y * 0.3f else amount.y
                    drag += Offset(amount.x, dy)
                    scope.launch { cardState.offset.snapTo(drag) }
                }
            }
            .clickable(onClickLabel = "Open story details") { if (!cardState.exiting) latestOnOpen() },
    ) {
        StoryCardContent(story, metadata, Modifier.fillMaxSize(), elevated = true)
        SwipeOverlay(xProgress, upProgress)
    }
}

/** SAVE / SKIP / DETAILS stamps; shape and text carry the meaning, not just color. */
@Composable
fun SwipeOverlay(xProgress: Float, upProgress: Float) {
    val colors = LocalHackerDeckColors.current
    Box(Modifier.fillMaxSize().padding(22.dp)) {
        if (xProgress > 0.05f) Stamp("SAVE", colors.success, Modifier.align(Alignment.TopStart).rotate(-10f).graphicsLayer { alpha = xProgress })
        if (xProgress < -0.05f) Stamp("SKIP", colors.skip, Modifier.align(Alignment.TopEnd).rotate(10f).graphicsLayer { alpha = -xProgress })
        if (upProgress > 0.05f) Stamp("DETAILS", MaterialTheme.colorScheme.primary, Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = upProgress })
    }
}

@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 2.sp),
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            .border(2.5.dp, color, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

fun storyKind(story: StoryEntity): String? = when {
    story.type == "job" -> "JOB"
    story.type == "poll" -> "POLL"
    story.title.startsWith("Ask HN", ignoreCase = true) -> "ASK HN"
    story.title.startsWith("Show HN", ignoreCase = true) -> "SHOW HN"
    story.title.startsWith("Tell HN", ignoreCase = true) -> "TELL HN"
    story.title.startsWith("Launch HN", ignoreCase = true) -> "LAUNCH HN"
    else -> null
}

@Composable
fun StoryCardContent(story: StoryEntity, metadata: ArticleMetadataEntity?, modifier: Modifier = Modifier, elevated: Boolean = true) {
    val settings = LocalSettings.current
    val image = metadata?.imageUrl?.takeIf { settings.showThumbnails }
    val textPreview = remember(story.text) { HtmlBlockParser.plainText(story.text).takeIf { it.isNotBlank() } }
    val minutes = remember(textPreview) { textPreview?.let { readingMinutes(it.split(Regex("\\s+")).size) } }
    val kind = storyKind(story)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (elevated) 6.dp else 0.dp,
    ) {
        // Only the front card drifts; the ones behind it hold still to save battery.
        val phase = rememberFluidPhase(animate = elevated && !settings.reducedMotion)
        val dark = isSurfaceDark()
        Column(Modifier.fillMaxSize().fluidBackground(story.id, phase, dark)) {
            var imageFailed by remember(image) { mutableStateOf(false) }
            if (image != null && !imageFailed) {
                SubcomposeAsyncImage(
                    model = image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().weight(0.42f).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    onError = { imageFailed = true },
                )
            }
            Column(Modifier.fillMaxWidth().weight(0.58f).padding(horizontal = 24.dp, vertical = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DomainIdentity(story.domain, metadata?.faviconUrl, Modifier.weight(1f, fill = false))
                    kind?.let { Spacer(Modifier.width(10.dp)); Pill(it, container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer) }
                    minutes?.let { Spacer(Modifier.width(8.dp)); Pill("$it MIN READ") }
                }
                Spacer(Modifier.height(if (image == null) 28.dp else 14.dp))
                if (image == null) {
                    Box(Modifier.width(28.dp).height(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Spacer(Modifier.height(16.dp))
                }
                Text(
                    story.title,
                    style = if (image == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                    maxLines = if (image == null) 6 else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                val body = metadata?.description ?: textPreview
                if (body != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (image == null) 6 else 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
                StoryMetadataRow(story.score, story.comments, story.author, story.time)
            }
        }
    }
}

@Composable
fun SwipeActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 64.dp,
    filled: Boolean = false,
    enabled: Boolean = true,
) {
    val container = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = container,
        contentColor = content,
        border = if (filled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (filled) 3.dp else 0.dp,
        modifier = modifier.size(size).graphicsLayer { alpha = if (enabled) 1f else 0.38f }.semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * 0.4f)) }
    }
}

@Composable
fun SwipeActionBar(onSkip: () -> Unit, onUndo: () -> Unit, onSave: () -> Unit, canUndo: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SwipeActionButton(Icons.Filled.Close, "Skip", onSkip, enabled = enabled)
        Spacer(Modifier.width(28.dp))
        SwipeActionButton(Icons.AutoMirrored.Filled.Undo, "Undo last swipe", onUndo, size = 48.dp, enabled = canUndo)
        Spacer(Modifier.width(28.dp))
        SwipeActionButton(Icons.Filled.Bookmark, "Save", onSave, filled = true, enabled = enabled)
    }
}

// Preview with clearly labelled sample data.
@Preview(widthDp = 360, heightDp = 560)
@Composable
private fun PreviewCard() = HackerDeckTheme {
    StoryCardContent(
        StoryEntity(1, "Sample: Building a database in 1,000 lines of Rust", "https://example.com/post", "example.com", "sample_author",
            0, 312, 87, "story", null, emptyList(), 0),
        null, Modifier.padding(16.dp).fillMaxSize(),
    )
}
