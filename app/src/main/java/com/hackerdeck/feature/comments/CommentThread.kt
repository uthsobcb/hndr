package com.hackerdeck.feature.comments

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hackerdeck.core.common.copyToClipboard
import com.hackerdeck.core.common.hnItemUrl
import com.hackerdeck.core.common.openWeb
import com.hackerdeck.core.common.relativeTime
import com.hackerdeck.core.common.shareText
import com.hackerdeck.core.designsystem.HtmlContent
import com.hackerdeck.core.designsystem.LocalSettings
import com.hackerdeck.core.designsystem.rememberHtmlParser

private const val MAX_INDENT_DEPTH = 5
private val IndentStep = 14.dp

/** Thread lines for each ancestor level; indentation caps at [MAX_INDENT_DEPTH] so deep replies stay readable. */
private fun Modifier.threadLines(depth: Int, color: androidx.compose.ui.graphics.Color) = drawBehind {
    val levels = minOf(depth, MAX_INDENT_DEPTH)
    for (i in 0 until levels) {
        val x = 20.dp.toPx() + i * IndentStep.toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommentItem(row: CommentRow.Comment, opAuthor: String?, onToggle: () -> Unit, onOpenUser: (String) -> Unit) {
    val context = LocalContext.current
    val node = row.node
    var menu by remember { mutableStateOf(false) }
    val parser = rememberHtmlParser { context.openWeb(it) }
    val blocks = remember(node.html, parser) { parser.parse(node.html) }
    val indent = 20.dp + IndentStep * minOf(row.depth, MAX_INDENT_DEPTH)
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val link = hnItemUrl(node.id)
    val reduced = LocalSettings.current.reducedMotion

    Box(
        Modifier.fillMaxWidth()
            .threadLines(row.depth, lineColor)
            .combinedClickable(
                onClick = onToggle, onClickLabel = if (row.collapsed) "Expand thread" else "Collapse thread",
                onLongClick = { menu = true }, onLongClickLabel = "Comment actions",
            )
            .semantics {
                stateDescription = if (row.collapsed) "Collapsed" else "Expanded"
                customActions = buildList {
                    node.author?.let { a -> add(CustomAccessibilityAction("View $a's profile") { onOpenUser(a); true }) }
                    add(CustomAccessibilityAction("Copy comment link") { context.copyToClipboard("Comment link", link); true })
                    add(CustomAccessibilityAction("Share comment") { context.shareText(link); true })
                }
            }
            .padding(start = indent, end = 20.dp, top = 12.dp, bottom = 12.dp)
            .then(if (reduced) Modifier else Modifier.animateContentSize()),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isOp = node.author != null && node.author == opAuthor
                Text(
                    node.author ?: "[deleted]",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isOp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                if (isOp) Text("  OP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                if (node.time > 0) Text("  ·  ${relativeTime(node.time)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (row.collapsed) Text(if (row.hiddenCount > 0) "  ·  +${row.hiddenCount} hidden" else "  ·  collapsed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!row.collapsed) {
                Spacer(Modifier.height(6.dp))
                when {
                    node.deleted -> Text("Comment deleted", style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    node.dead -> Text("Comment flagged", style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    blocks.isEmpty() -> Text("Empty comment", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> HtmlContent(blocks, textStyle = MaterialTheme.typography.bodyMedium, spacing = 8.dp)
                }
            }
        }
        DropdownMenu(menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(if (row.collapsed) "Expand thread" else "Collapse thread") }, onClick = { menu = false; onToggle() })
            node.author?.let { a -> DropdownMenuItem(text = { Text("View $a") }, onClick = { menu = false; onOpenUser(a) }) }
            DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; context.copyToClipboard("Comment link", link) })
            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; context.shareText(link) })
            DropdownMenuItem(text = { Text("Open on Hacker News") }, onClick = { menu = false; context.openWeb(link) })
        }
    }
}

@Composable
fun CommentMoreRow(row: CommentRow.More, onLoad: () -> Unit) {
    // The root list pages in automatically as it scrolls into view; replies wait for a tap.
    if (row.isRoot && !row.loading && !row.failed) LaunchedEffect(row.remaining) { onLoad() }
    val indent = 20.dp + IndentStep * minOf(row.depth, MAX_INDENT_DEPTH)
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().threadLines(row.depth, lineColor).padding(start = indent - 12.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            row.loading -> Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            row.failed -> TextButton(onClick = onLoad) { Text("Couldn't load comments · Retry", color = MaterialTheme.colorScheme.error) }
            else -> TextButton(onClick = onLoad) {
                val n = row.remaining
                Text(
                    if (row.isRoot) "Load more comments ($n)" else if (n == 1) "Show 1 reply" else "Show $n replies",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
