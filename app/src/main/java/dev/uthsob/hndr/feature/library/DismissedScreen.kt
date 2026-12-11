package dev.uthsob.hndr.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.uthsob.hndr.core.designsystem.AppTopBar
import dev.uthsob.hndr.core.designsystem.ConfirmationDialog
import dev.uthsob.hndr.core.designsystem.DomainIdentity
import dev.uthsob.hndr.core.designsystem.EmptyState
import dev.uthsob.hndr.core.designsystem.LoadingSkeleton
import dev.uthsob.hndr.core.designsystem.StoryMetadataRow

@Composable
fun DismissedScreen(onBack: () -> Unit, onOpenStory: (Long) -> Unit, viewModel: DismissedViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Dismissed", subtitle = "Stories you skipped", navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) {
            if (!items.isNullOrEmpty()) TextButton(onClick = { confirm = true }) { Text("Restore all") }
        }
        val list = items
        when {
            list == null -> LoadingSkeleton(Modifier.padding(20.dp), lines = 5)
            list.isEmpty() -> EmptyState("Nothing dismissed", "Stories you swipe left on appear here, in case you change your mind.")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.id }) { s ->
                    Column(Modifier.fillMaxWidth().clickable { onOpenStory(s.id) }.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        DomainIdentity(s.domain, null)
                        Spacer(Modifier.height(6.dp))
                        Text(s.title, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StoryMetadataRow(s.score, s.comments, s.author, s.time, Modifier.weight(1f))
                            TextButton(onClick = { viewModel.restore(s.id) }) { Text("Restore") }
                            TextButton(onClick = { viewModel.save(s.id) }) { Text("Save") }
                        }
                    }
                    HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
    if (confirm) ConfirmationDialog(
        "Restore all dismissed stories?", "They may appear in your deck again.", "Restore all",
        onConfirm = viewModel::clearAll, onDismiss = { confirm = false }, destructive = false,
    )
}
