package dev.uthsob.hndr.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import dev.uthsob.hndr.core.designsystem.rememberHaptics
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewHeadline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import dev.uthsob.hndr.core.common.hnItemUrl
import dev.uthsob.hndr.core.common.openWeb
import dev.uthsob.hndr.core.common.shareText
import dev.uthsob.hndr.core.database.LibraryItem
import dev.uthsob.hndr.core.designsystem.AppTopBar
import dev.uthsob.hndr.core.designsystem.ConfirmationDialog
import dev.uthsob.hndr.core.designsystem.EmptyState
import dev.uthsob.hndr.core.designsystem.LoadingSkeleton
import dev.uthsob.hndr.core.designsystem.StoryListItem
import dev.uthsob.hndr.core.designsystem.toast
import dev.uthsob.hndr.domain.model.LibraryFilter
import dev.uthsob.hndr.domain.model.LibrarySort
import dev.uthsob.hndr.feature.collections.CollectionCard
import dev.uthsob.hndr.feature.collections.CollectionPickerDialog
import dev.uthsob.hndr.feature.collections.NameDialog
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    snackbar: SnackbarHostState,
    onOpenStory: (Long) -> Unit,
    onOpenCollection: (Long) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val compact = settings?.libraryCompact == true
    var sortMenu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<Set<Long>?>(null) }
    var pickFor by remember { mutableStateOf<Set<Long>?>(null) }
    var newCollection by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m ->
            launch {
                val r = snackbar.toast(m.text, actionLabel = m.undo?.let { "Undo" })
                if (r == SnackbarResult.ActionPerformed) m.undo?.invoke()
            }
        }
    }
    BackHandler(selection.isNotEmpty()) { viewModel.clearSelection() }

    Column(Modifier.fillMaxSize()) {
        if (selection.isEmpty()) {
            AppTopBar("Library", subtitle = "$total saved · $unread unread") {
                IconButton(onClick = viewModel::toggleLayout) {
                    Icon(if (compact) Icons.Outlined.ViewAgenda else Icons.Outlined.ViewHeadline, if (compact) "Comfortable layout" else "Compact layout")
                }
                Column {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, "Sort: ${query.sort.label}") }
                    DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                        LibrarySort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label, color = if (s == query.sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                                onClick = { viewModel.setSort(s); sortMenu = false },
                            )
                        }
                    }
                }
            }
        } else {
            SelectionBar(
                count = selection.size,
                archived = query.filter == LibraryFilter.ARCHIVED,
                onClose = viewModel::clearSelection,
                onRead = { viewModel.setRead(selection, true) },
                onArchive = { viewModel.setArchived(selection, query.filter != LibraryFilter.ARCHIVED) },
                onCollect = { pickFor = selection },
                onRemove = { confirmRemove = selection },
            )
        }

        OutlinedTextField(
            value = query.search,
            onValueChange = viewModel::setSearch,
            placeholder = { Text("Search titles, sites, authors") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = { if (query.search.isNotEmpty()) IconButton(onClick = { viewModel.setSearch("") }) { Icon(Icons.Outlined.Close, "Clear search") } },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )

        val tabs: List<Pair<String, LibraryFilter?>> = LibraryFilter.entries.map { it.label to it } + ("Collections" to null)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tabs) { (label, f) ->
                FilterChip(
                    selected = query.filter == f, onClick = { viewModel.setFilter(f) }, label = { Text(label) }, shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.onSurface, selectedLabelColor = MaterialTheme.colorScheme.surface),
                    border = FilterChipDefaults.filterChipBorder(true, query.filter == f, borderColor = MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }

        if (query.filter == null) {
            LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { OutlinedButton(onClick = { newCollection = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CreateNewFolder, null); Text("  New collection") } }
                if (collections.isEmpty()) item {
                    EmptyState("No collections yet", "Group saved stories by theme — Systems Programming, Weekend Reading, anything you like.")
                }
                items(collections, key = { it.collection.id }) { CollectionCard(it, onClick = { onOpenCollection(it.collection.id) }) }
            }
        } else {
            val list = items
            when {
                list == null -> Column(Modifier.padding(20.dp)) { LoadingSkeleton(lines = 6) }
                list.isEmpty() -> LibraryEmpty(query)
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(list, key = { it.story.id }) { item ->
                        Column(Modifier.animateItem()) {
                        LibraryRow(
                            item, compact, settings?.showThumbnails != false, item.story.id in selection, selection.isNotEmpty(),
                            onOpen = { onOpenStory(item.story.id) },
                            onToggleSelect = { viewModel.toggleSelect(item.story.id) },
                            onRead = { viewModel.setRead(listOf(item.story.id), !item.isRead) },
                            onArchive = { viewModel.setArchived(listOf(item.story.id), !item.isArchived) },
                            onCollect = { pickFor = setOf(item.story.id) },
                            onRemove = { viewModel.remove(setOf(item.story.id)) },
                            onOpenArticle = { viewModel.markOpened(item.story.id) },
                        )
                        HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    confirmRemove?.let { ids ->
        ConfirmationDialog(
            title = if (ids.size == 1) "Remove this story?" else "Remove ${ids.size} stories?",
            body = "They'll be removed from your library and any collections. You can undo this right after.",
            confirmLabel = "Remove",
            onConfirm = { viewModel.remove(ids) },
            onDismiss = { confirmRemove = null },
        )
    }
    pickFor?.let { ids ->
        CollectionPickerDialog(collections, emptySet(), onConfirm = { viewModel.addToCollections(ids, it) }, onCreate = viewModel::createCollection, onDismiss = { pickFor = null })
    }
    if (newCollection) NameDialog("New collection", confirm = "Create", onConfirm = viewModel::createCollection, onDismiss = { newCollection = false })
}

@Composable
private fun SelectionBar(count: Int, archived: Boolean, onClose: () -> Unit, onRead: () -> Unit, onArchive: () -> Unit, onCollect: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Clear selection") }
        Text("$count selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onRead) { Icon(Icons.Outlined.DoneAll, "Mark as read") }
        IconButton(onClick = onArchive) { Icon(if (archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, if (archived) "Unarchive" else "Archive") }
        IconButton(onClick = onCollect) { Icon(Icons.Outlined.CreateNewFolder, "Add to collection") }
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "Remove from library") }
    }
}

@Composable
fun LibraryRow(
    item: LibraryItem,
    compact: Boolean,
    showThumbnail: Boolean,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onRead: () -> Unit,
    onArchive: () -> Unit,
    onCollect: (() -> Unit)?,
    onRemove: () -> Unit,
    onOpenArticle: () -> Unit,
    removeLabel: String = "Remove from library",
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val s = item.story
    SwipeRow(item, enabled = !selecting, onRead = onRead, onArchive = onArchive) {
    StoryListItem(
        item, compact, showThumbnail, selected,
        onClick = { if (selecting) onToggleSelect() else onOpen() },
        onLongClick = onToggleSelect,
    ) {
        if (!selecting) Column {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Actions for ${s.title}") }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (s.url != null) DropdownMenuItem(text = { Text("Read original article") }, onClick = { menu = false; onOpenArticle(); context.openWeb(s.url) })
                DropdownMenuItem(text = { Text(if (item.isRead) "Mark as unread" else "Mark as read") }, onClick = { menu = false; onRead() })
                DropdownMenuItem(text = { Text(if (item.isArchived) "Unarchive" else "Archive") }, onClick = { menu = false; onArchive() })
                onCollect?.let { c -> DropdownMenuItem(text = { Text("Add to collection") }, onClick = { menu = false; c() }) }
                DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; context.shareText("${s.title}\n${s.url ?: hnItemUrl(s.id)}", s.title) })
                DropdownMenuItem(text = { Text("Select") }, onClick = { menu = false; onToggleSelect() })
                DropdownMenuItem(text = { Text(removeLabel, color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onRemove() })
            }
        }
    }
    }
}

/** Swipe right toggles read, swipe left toggles archive. The row springs back; the list animates any removal. */
@Composable
private fun SwipeRow(item: LibraryItem, enabled: Boolean, onRead: () -> Unit, onArchive: () -> Unit, content: @Composable () -> Unit) {
    val haptics = rememberHaptics()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { haptics.confirm(); onRead() }
            SwipeToDismissBoxValue.EndToStart -> { haptics.confirm(); onArchive() }
            SwipeToDismissBoxValue.Settled -> {}
        }
        false
    })
    SwipeToDismissBox(
        state,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val (color, icon, label) = if (toEnd) {
                Triple(MaterialTheme.colorScheme.primaryContainer, Icons.Outlined.DoneAll, if (item.isRead) "Unread" else "Read")
            } else {
                Triple(MaterialTheme.colorScheme.surfaceContainerHighest, if (item.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, if (item.isArchived) "Unarchive" else "Archive")
            }
            Row(
                Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp),
                horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) { content() }
    }
}

@Composable
private fun LibraryEmpty(q: LibraryQuery) {
    when {
        q.search.isNotEmpty() -> EmptyState("No matches", "Nothing in your library matches “${q.search}”.")
        q.filter == LibraryFilter.UNREAD -> EmptyState("Nothing unread", "You've read everything you saved. Nice.")
        q.filter == LibraryFilter.READ -> EmptyState("Nothing read yet", "Stories you open or mark as read show up here.")
        q.filter == LibraryFilter.ARCHIVED -> EmptyState("No archived stories", "Archive stories you're done with to keep your library tidy.")
        else -> EmptyState("Your library is empty", "Swipe right on a story in Discover to save it here. Saved stories stay available offline.")
    }
}

