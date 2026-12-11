package dev.uthsob.hndr.feature.story

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import dev.uthsob.hndr.core.designsystem.toast
import kotlinx.coroutines.launch
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import dev.uthsob.hndr.core.common.copyToClipboard
import dev.uthsob.hndr.core.common.hnItemUrl
import dev.uthsob.hndr.core.common.hnUserUrl
import dev.uthsob.hndr.core.common.longDateTime
import dev.uthsob.hndr.core.common.openWeb
import dev.uthsob.hndr.core.common.shareText
import dev.uthsob.hndr.core.common.shortDate
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.core.designsystem.BookmarkButton
import dev.uthsob.hndr.core.designsystem.DomainIdentity
import dev.uthsob.hndr.core.designsystem.EmptyState
import dev.uthsob.hndr.core.designsystem.HtmlContent
import dev.uthsob.hndr.core.designsystem.LoadingSkeleton
import dev.uthsob.hndr.core.designsystem.OfflineBanner
import dev.uthsob.hndr.core.designsystem.Pill
import dev.uthsob.hndr.core.designsystem.SectionLabel
import dev.uthsob.hndr.core.designsystem.StoryMetadataRow
import dev.uthsob.hndr.core.designsystem.rememberHaptics
import dev.uthsob.hndr.core.designsystem.rememberHtmlParser
import dev.uthsob.hndr.feature.collections.CollectionPickerDialog
import dev.uthsob.hndr.feature.comments.CommentItem
import dev.uthsob.hndr.feature.comments.CommentMoreRow
import dev.uthsob.hndr.feature.comments.CommentRow
import dev.uthsob.hndr.feature.discover.storyKind

@Composable
fun StoryScreen(snackbar: SnackbarHostState, onBack: () -> Unit, onOpenReader: (Long) -> Unit, viewModel: StoryViewModel = hiltViewModel()) {
    val story by viewModel.story.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    val tree by viewModel.comments.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val inCollections by viewModel.storyCollections.collectAsStateWithLifecycle()
    val user by viewModel.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var menu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val scrolledPastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { launch { snackbar.toast(it) } }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            // The title joins the bar once the header has scrolled away, so you always know which story you're in.
            Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                androidx.compose.animation.AnimatedVisibility(visible = scrolledPastHeader && story != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                    Text(story?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            story?.let { s ->
                BookmarkButton(saved != null, onToggle = { if (saved == null) haptics.confirm() else haptics.tick(); viewModel.toggleSaved() })
                IconButton(onClick = { context.shareText("${s.title}\n${s.url ?: hnItemUrl(s.id)}", s.title) }) { Icon(Icons.Outlined.Share, "Share story") }
                Column {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More actions") }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Open discussion on Hacker News") }, onClick = { menu = false; context.openWeb(hnItemUrl(s.id)) })
                        DropdownMenuItem(text = { Text("Add to collection") }, onClick = { menu = false; picker = true })
                        saved?.let { sv ->
                            DropdownMenuItem(text = { Text(if (sv.isRead) "Mark as unread" else "Mark as read") }, onClick = { menu = false; viewModel.setRead(!sv.isRead) })
                        }
                        DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; context.copyToClipboard("Story link", s.url ?: hnItemUrl(s.id)) })
                    }
                }
            }
        }
        OfflineBanner(!online)

        val s = story
        when {
            s == null && missing -> EmptyState(
                "Story unavailable",
                "This story may have been deleted, or it isn't cached and you're offline.",
            ) { OutlinedButton(onClick = onBack) { Text("Go back") } }
            s == null -> Column(Modifier.padding(24.dp)) { LoadingSkeleton(lines = 2, lineHeight = 26.dp); Spacer(Modifier.height(24.dp)); LoadingSkeleton(lines = 5) }
            else -> {
                val rows = remember(tree) { tree?.rows().orEmpty() }
                // List indices of top-level comments (two header items come first).
                val roots = remember(rows) { rows.mapIndexedNotNull { i, r -> (i + 2).takeIf { r is CommentRow.Comment && r.depth == 0 } } }
                Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
                    item(key = "header") {
                        StoryHeader(
                            s, metadata?.description, metadata?.imageUrl?.takeIf { settings?.showThumbnails != false }, metadata?.faviconUrl,
                            onRead = { viewModel.onArticleOpened(); context.openWeb(s.url) },
                            onReader = { viewModel.onArticleOpened(); onOpenReader(s.id) },
                            onOpenUser = viewModel::loadUser,
                        )
                    }
                    item(key = "comments-header") {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Discussion", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                            Text("${s.comments} comments", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    when {
                        tree == null -> item { Column(Modifier.padding(20.dp)) { LoadingSkeleton(lines = 4) } }
                        s.kids.isEmpty() -> item {
                            Text(
                                if (s.type == "job") "Job posts don't have discussions." else "No comments yet.",
                                Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        else -> items(rows, key = { it.key }, contentType = { it::class }) { row ->
                            when (row) {
                                is CommentRow.Comment -> CommentItem(row, s.author, onToggle = { viewModel.toggleCollapse(row.node.id) }, onOpenUser = viewModel::loadUser)
                                is CommentRow.More -> CommentMoreRow(row, onLoad = { viewModel.loadMore(row.parentId) })
                            }
                        }
                    }
                }
                if (roots.size > 1) {
                    SmallFloatingActionButton(
                        onClick = {
                            haptics.tick()
                            val next = roots.firstOrNull { it > listState.firstVisibleItemIndex } ?: roots.first()
                            scope.launch { listState.animateScrollToItem(next) }
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).semantics { contentDescription = "Jump to next top-level comment" },
                    ) { Icon(Icons.Outlined.KeyboardArrowDown, null) }
                }
                }
            }
        }
    }

    if (picker) {
        CollectionPickerDialog(collections, inCollections, onConfirm = viewModel::applyCollections, onCreate = viewModel::createCollection, onDismiss = { picker = false })
    }
    user?.let { UserSheet(it, onDismiss = viewModel::dismissUser) }
}

@Composable
private fun StoryHeader(
    story: StoryEntity,
    description: String?,
    image: String?,
    favicon: String?,
    onRead: () -> Unit,
    onReader: () -> Unit,
    onOpenUser: (String) -> Unit,
) {
    val context = LocalContext.current
    val parser = rememberHtmlParser { context.openWeb(it) }
    val blocks = remember(story.text, parser) { parser.parse(story.text) }
    Column(Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (image != null) {
            SubcomposeAsyncImage(
                image, null, contentScale = ContentScale.Crop, error = {},
                modifier = Modifier.fillMaxWidth().aspectRatio(1.91f).clip(MaterialTheme.shapes.medium),
            )
            Spacer(Modifier.height(18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            DomainIdentity(story.domain, favicon, Modifier.weight(1f, fill = false))
            storyKind(story)?.let { Spacer(Modifier.padding(start = 10.dp)); Pill(it) }
        }
        Spacer(Modifier.height(12.dp))
        SelectionContainer { Text(story.title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() }) }
        Spacer(Modifier.height(12.dp))
        StoryMetadataRow(story.score, story.comments, null, 0)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            story.author?.let { a ->
                Text("by ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { onOpenUser(a) }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(a) }
            }
            if (story.time > 0) Text(longDateTime(story.time * 1000), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (description != null) {
            Spacer(Modifier.height(12.dp))
            SectionLabel("From the article")
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (blocks.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            SelectionContainer { HtmlContent(blocks) }
        }
        Spacer(Modifier.height(20.dp))
        if (story.url != null) {
            Button(onClick = onRead, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Outlined.OpenInBrowser, null)
                Spacer(Modifier.padding(start = 8.dp))
                Text("Read original article")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onReader, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null)
                Spacer(Modifier.padding(start = 8.dp))
                Text("Reader mode")
            }
        }
        TextButton(onClick = { context.openWeb(hnItemUrl(story.id)) }, modifier = Modifier.fillMaxWidth()) { Text("Open discussion on Hacker News") }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UserSheet(state: UserState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state) {
                UserState.Loading -> LoadingSkeleton(lines = 3)
                UserState.Failed -> Text("Couldn't load this profile.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                is UserState.Loaded -> {
                    val u = state.user
                    Text(u.id, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text("${u.karma} karma · joined ${shortDate(u.created * 1000)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val parser = rememberHtmlParser { context.openWeb(it) }
                    val about = remember(u.about, parser) { parser.parse(u.about) }
                    if (about.isNotEmpty()) { Spacer(Modifier.height(4.dp)); SelectionContainer { HtmlContent(about, textStyle = MaterialTheme.typography.bodyMedium) } }
                    TextButton(onClick = { context.openWeb(hnUserUrl(u.id)) }) { Text("Open profile on Hacker News") }
                }
            }
        }
    }
}

