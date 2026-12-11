package dev.uthsob.hndr.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import dev.uthsob.hndr.core.common.HtmlBlock
import dev.uthsob.hndr.core.common.HtmlBlockParser
import dev.uthsob.hndr.core.common.relativeTime
import dev.uthsob.hndr.core.common.shortDate
import dev.uthsob.hndr.core.database.LibraryItem

// ---------------------------------------------------------------- headers & chrome

@Composable
fun AppTopBar(title: String, modifier: Modifier = Modifier, subtitle: String? = null, navigation: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = if (navigation == null) 20.dp else 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        actions()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun OfflineBanner(offline: Boolean, modifier: Modifier = Modifier, message: String = "Offline — showing saved and cached content") {
    AnimatedVisibility(offline, modifier, enter = expandVertically(), exit = shrinkVertically()) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 20.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- states

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, icon: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon?.let { it(); Spacer(Modifier.height(20.dp)) }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() }, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier, title: String = "Something went wrong") {
    EmptyState(title, message, modifier) {
        onRetry?.let { Button(onClick = it) { Text("Try again") } }
    }
}

@Composable
fun LoadingSkeleton(modifier: Modifier = Modifier, lines: Int = 3, lineHeight: Dp = 14.dp) {
    val reduced = LocalSettings.current.reducedMotion
    val alpha = if (reduced) 0.6f else {
        val t = rememberInfiniteTransition(label = "skeleton")
        t.animateFloat(0.35f, 0.75f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "a").value
    }
    Column(modifier.semantics { contentDescription = "Loading" }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(lines) { i ->
            Box(
                Modifier.fillMaxWidth(if (i == lines - 1) 0.6f else 1f).height(lineHeight)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        }
    }
}

@Composable
fun ConfirmationDialog(title: String, body: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- story bits

@Composable
fun DomainIdentity(domain: String?, faviconUrl: String?, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelMedium) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val letter = (domain ?: "Y").first().uppercaseChar().toString()
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Text(letter, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (faviconUrl != null) {
                AsyncImage(faviconUrl, null, Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(domain ?: "news.ycombinator.com", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StoryMetadataRow(points: Int, comments: Int, author: String?, time: Long, modifier: Modifier = Modifier, showAuthor: Boolean = true) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelMedium
    val description = buildString {
        append("$points points, $comments comments")
        if (showAuthor && author != null) append(", by $author")
        if (time > 0) append(", ${relativeTime(time)}")
    }
    Row(
        modifier.horizontalScroll(rememberScrollState()).semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.KeyboardArrowUp, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text("$points", style = style.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.width(12.dp))
        Icon(Icons.AutoMirrored.Outlined.Comment, null, Modifier.size(14.dp), tint = muted)
        Spacer(Modifier.width(4.dp))
        Text("$comments", style = style, color = muted)
        if (showAuthor && author != null) {
            Dot()
            Text(author, style = style, color = muted, maxLines = 1)
        }
        if (time > 0) {
            Dot()
            Text(relativeTime(time), style = style, color = muted, maxLines = 1)
        }
    }
}

@Composable
private fun Dot() = Text("  ·  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)

@Composable
fun BookmarkButton(saved: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = LocalSettings.current.reducedMotion
    val pop by animateFloatAsState(
        targetValue = if (saved) 1f else 0f,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.35f, stiffness = 500f), label = "pop",
    )
    IconButton(onClick = onToggle, modifier = modifier.semantics { stateDescription = if (saved) "Saved" else "Not saved" }) {
        Icon(
            if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = if (saved) "Remove from library" else "Save to library",
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.graphicsLayer { val s = if (saved) 0.7f + 0.3f * pop else 1f; scaleX = s; scaleY = s },
        )
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.surfaceContainerHigh, content: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = content,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(container).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StoryListItem(
    item: LibraryItem,
    compact: Boolean,
    showThumbnail: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val s = item.story
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val state = buildString {
        append(if (item.isRead) "Read" else "Unread")
        if (item.isArchived) append(", archived")
        if (selected) append(", selected")
    }
    Row(
        modifier.fillMaxWidth().background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Select")
            .semantics { stateDescription = state }
            .padding(horizontal = 20.dp, vertical = if (compact) 10.dp else 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (selected) {
            Icon(Icons.Filled.CheckCircle, null, Modifier.padding(end = 12.dp, top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
        } else if (!item.isRead) {
            Box(Modifier.padding(top = 8.dp, end = 10.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            DomainIdentity(s.domain, item.faviconUrl)
            Spacer(Modifier.height(6.dp))
            Text(
                s.title,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = if (item.isRead) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${s.score} pts · ${s.comments} comments · saved ${shortDate(item.savedAt)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.isRead) { Spacer(Modifier.width(8.dp)); Pill("READ") }
            }
        }
        if (!compact && showThumbnail && item.imageUrl != null) {
            Spacer(Modifier.width(14.dp))
            SubcomposeAsyncImage(
                item.imageUrl, null,
                Modifier.size(76.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
                error = {}, loading = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)) },
            )
        }
        trailing()
    }
}

// ---------------------------------------------------------------- rich text

@Composable
fun rememberHtmlParser(onLink: (String) -> Unit): HtmlBlockParser {
    val link = LocalHackerDeckColors.current.link
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    return remember(link, codeBg) {
        HtmlBlockParser(
            TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)),
            SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg),
            onLink,
        )
    }
}

@Composable
fun HtmlContent(blocks: List<HtmlBlock>, modifier: Modifier = Modifier, textStyle: TextStyle = MaterialTheme.typography.bodyLarge, spacing: Dp = 12.dp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        blocks.forEach { block ->
            when (block) {
                is HtmlBlock.Paragraph -> Text(block.text, style = textStyle)
                is HtmlBlock.Heading -> Text(block.text, style = textStyle.copy(fontWeight = FontWeight.Bold, fontSize = textStyle.fontSize * 1.2f), modifier = Modifier.semantics { heading() })
                is HtmlBlock.Quote -> {
                    val bar = MaterialTheme.colorScheme.outline
                    Text(
                        block.text, style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                            .drawBehind { drawRect(bar, size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) }
                            .padding(start = 12.dp),
                    )
                }
                is HtmlBlock.Code -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        block.code, style = textStyle.copy(fontFamily = FontFamily.Monospace, fontSize = textStyle.fontSize * 0.85f, lineHeight = textStyle.lineHeight * 0.85f),
                        softWrap = false, modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                    )
                }
                is HtmlBlock.ListItem -> Row {
                    Text(block.marker, style = textStyle, modifier = Modifier.widthIn(min = 22.dp))
                    Text(block.text, style = textStyle)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- previews (sample data, preview only)

@Preview(showBackground = true)
@Composable
private fun PreviewStates() = HackerDeckTheme {
    Column(Modifier.padding(16.dp)) {
        StoryMetadataRow(points = 128, comments = 42, author = "sample_user", time = 0)
        OfflineBanner(true)
        LoadingSkeleton()
        EmptyState("You're all caught up.", "Sample empty state") { OutlinedButton({}) { Text("Refresh") } }
    }
}
