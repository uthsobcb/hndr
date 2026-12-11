package dev.uthsob.hndr.feature.collections

import dev.uthsob.hndr.core.designsystem.toast
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dev.uthsob.hndr.app.navigation.CollectionRoute
import dev.uthsob.hndr.core.designsystem.AppTopBar
import dev.uthsob.hndr.core.designsystem.ConfirmationDialog
import dev.uthsob.hndr.core.designsystem.EmptyState
import dev.uthsob.hndr.data.repository.DuplicateCollectionException
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.feature.library.LibraryRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val library: LibraryRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    val id = savedState.toRoute<CollectionRoute>().id
    val collection = library.collection(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val items = library.collectionItems(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun rename(name: String) = viewModelScope.launch {
        try { library.renameCollection(id, name) } catch (e: DuplicateCollectionException) { _messages.send(e.message!!) }
    }
    fun delete() = viewModelScope.launch { library.deleteCollection(id) }
    fun removeStory(storyId: Long) = viewModelScope.launch { library.removeFromCollection(id, listOf(storyId)) }
    fun setRead(storyId: Long, read: Boolean) = viewModelScope.launch { library.setRead(listOf(storyId), read) }
    fun setArchived(storyId: Long, archived: Boolean) = viewModelScope.launch { library.setArchived(listOf(storyId), archived) }
}

@Composable
fun CollectionScreen(snackbar: SnackbarHostState, onBack: () -> Unit, onOpenStory: (Long) -> Unit, viewModel: CollectionViewModel = hiltViewModel()) {
    val collection by viewModel.collection.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { launch { snackbar.toast(it) } } }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(
            collection?.name ?: "",
            subtitle = if (items.size == 1) "1 story" else "${items.size} stories",
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        ) {
            Column {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Collection actions") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Delete collection", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleting = true })
                }
            }
        }
        if (items.isEmpty()) {
            EmptyState("Empty collection", "Add saved stories from the library or a story's menu.")
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(items, key = { it.story.id }) { item ->
                    LibraryRow(
                        item, settings?.libraryCompact == true, settings?.showThumbnails != false, false, false,
                        onOpen = { onOpenStory(item.story.id) }, onToggleSelect = {},
                        onRead = { viewModel.setRead(item.story.id, !item.isRead) },
                        onArchive = { viewModel.setArchived(item.story.id, !item.isArchived) },
                        onCollect = null, onRemove = { viewModel.removeStory(item.story.id) },
                        onOpenArticle = { viewModel.setRead(item.story.id, true) },
                        removeLabel = "Remove from collection",
                    )
                    HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
    if (renaming) NameDialog("Rename collection", collection?.name.orEmpty(), "Rename", onConfirm = viewModel::rename, onDismiss = { renaming = false })
    if (deleting) ConfirmationDialog(
        "Delete “${collection?.name}”?", "The collection is removed. The stories in it stay in your library.", "Delete",
        onConfirm = { viewModel.delete(); onBack() }, onDismiss = { deleting = false },
    )
}
