package dev.uthsob.hndr.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dev.uthsob.hndr.app.navigation.ReaderRoute
import dev.uthsob.hndr.core.common.HtmlBlock
import dev.uthsob.hndr.core.common.openWeb
import dev.uthsob.hndr.core.common.readingMinutes
import dev.uthsob.hndr.core.designsystem.HtmlContent
import dev.uthsob.hndr.core.designsystem.LoadingSkeleton
import dev.uthsob.hndr.core.designsystem.rememberHtmlParser
import dev.uthsob.hndr.data.metadata.ExtractedArticle
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.data.repository.StoryRepository
import dev.uthsob.hndr.domain.model.ReaderAppearance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val article: ExtractedArticle, val url: String) : ReaderState
    data class Failed(val url: String?) : ReaderState
}

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val stories: StoryRepository,
    private val library: LibraryRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    private val id = savedState.toRoute<ReaderRoute>().id
    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state = _state.asStateFlow()
    val settings = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    private var historyId: Long? = null
    private var completed = false

    init {
        viewModelScope.launch {
            val url = stories.story(id)?.url
            _state.value = if (url == null) ReaderState.Failed(null) else {
                runCatching { stories.article(url) }.getOrNull()?.let { ReaderState.Ready(it, url) } ?: ReaderState.Failed(url)
            }
            if (_state.value is ReaderState.Ready) historyId = library.recordOpened(id)
        }
    }

    /** Only reaching the end of extracted content counts as a completed read. */
    fun onReachedEnd() {
        val h = historyId ?: return
        if (completed) return
        completed = true
        viewModelScope.launch { library.markReadingCompleted(h, id) }
    }

    fun fontSize(delta: Int) = viewModelScope.launch { settingsRepo.update { it.copy(readerFontSize = (it.readerFontSize + delta).coerceIn(14, 26)) } }
    fun cycleAppearance() = viewModelScope.launch {
        settingsRepo.update { it.copy(readerAppearance = ReaderAppearance.entries[(it.readerAppearance.ordinal + 1) % ReaderAppearance.entries.size]) }
    }
}

private data class ReaderColors(val bg: Color, val fg: Color, val muted: Color)

private fun colorsFor(a: ReaderAppearance) = when (a) {
    ReaderAppearance.LIGHT -> ReaderColors(Color(0xFFFFFFFF), Color(0xFF171717), Color(0xFF6B6B6B))
    ReaderAppearance.DARK -> ReaderColors(Color(0xFF141414), Color(0xFFE8E8E8), Color(0xFFA3A3A3))
    ReaderAppearance.SEPIA -> ReaderColors(Color(0xFFF4ECD8), Color(0xFF3B2F1E), Color(0xFF7A6A52))
}

@Composable
fun ReaderScreen(onBack: () -> Unit, viewModel: ReaderViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appearance = settings?.readerAppearance ?: ReaderAppearance.LIGHT
    val colors = colorsFor(appearance)
    val fontSize = settings?.readerFontSize ?: 18
    val scroll = rememberScrollState()
    val progress by remember { derivedStateOf { if (scroll.maxValue <= 0) 0f else scroll.value.toFloat() / scroll.maxValue } }
    val url = (state as? ReaderState.Ready)?.url ?: (state as? ReaderState.Failed)?.url

    LaunchedEffect(progress, state) { if (state is ReaderState.Ready && scroll.maxValue > 0 && progress > 0.97f) viewModel.onReachedEnd() }

    CompositionLocalProvider(LocalContentColor provides colors.fg) {
        Column(Modifier.fillMaxSize().background(colors.bg)) {
            ReaderToolbar(
                onBack = onBack,
                onSmaller = { viewModel.fontSize(-1) },
                onLarger = { viewModel.fontSize(1) },
                onAppearance = viewModel::cycleAppearance,
                onOpenOriginal = url?.let { u -> { context.openWeb(u) } },
                appearanceLabel = appearance.name.lowercase(),
            )
            if (state is ReaderState.Ready) {
                LinearProgressIndicator(
                    progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary, trackColor = Color.Transparent, drawStopIndicator = {}, gapSize = 0.dp,
                )
            }
            when (val s = state) {
                ReaderState.Loading -> Column(Modifier.padding(24.dp)) { LoadingSkeleton(lines = 2, lineHeight = 24.dp); Spacer(Modifier.height(24.dp)); LoadingSkeleton(lines = 8) }
                is ReaderState.Failed -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    Text("Reader mode isn't available for this page", style = MaterialTheme.typography.headlineSmall, color = colors.fg)
                    Spacer(Modifier.height(8.dp))
                    Text("The article couldn't be extracted cleanly. It may need JavaScript, be behind a login or paywall, or not be an article.", color = colors.muted)
                    Spacer(Modifier.height(20.dp))
                    s.url?.let { Button(onClick = { context.openWeb(it) }) { Text("Open original website") } }
                    OutlinedButton(onClick = onBack) { Text("Back to discussion") }
                }
                is ReaderState.Ready -> {
                    val parser = rememberHtmlParser { context.openWeb(it) }
                    var blocks by remember(s.article.html) { mutableStateOf<List<HtmlBlock>?>(null) }
                    LaunchedEffect(s.article.html, parser) { blocks = withContext(Dispatchers.Default) { parser.parse(s.article.html) } }
                    Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.widthIn(max = 680.dp).padding(horizontal = 24.dp, vertical = 20.dp)) {
                            s.article.title?.let {
                                Text(it, style = MaterialTheme.typography.headlineLarge.copy(fontSize = (fontSize + 9).sp, lineHeight = (fontSize + 15).sp), color = colors.fg, modifier = Modifier.semantics { heading() })
                                Spacer(Modifier.height(8.dp))
                            }
                            readingMinutes(s.article.wordCount)?.let { Text("$it min read", style = MaterialTheme.typography.labelMedium, color = colors.muted) }
                            Spacer(Modifier.height(24.dp))
                            val b = blocks
                            if (b == null) LoadingSkeleton(lines = 8) else SelectionContainer {
                                HtmlContent(b, textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.6f).sp, color = colors.fg), spacing = (fontSize * 0.9f).dp)
                            }
                            Spacer(Modifier.height(32.dp))
                            Text("Extracted for reading. Formatting may differ from the original.", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                            Spacer(Modifier.height(12.dp))
                            Row {
                                OutlinedButton(onClick = onBack) { Text("Back to discussion") }
                                Spacer(Modifier.padding(start = 8.dp))
                                OutlinedButton(onClick = { context.openWeb(s.url) }) { Text("Original") }
                            }
                            Spacer(Modifier.height(32.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReaderToolbar(onBack: () -> Unit, onSmaller: () -> Unit, onLarger: () -> Unit, onAppearance: () -> Unit, onOpenOriginal: (() -> Unit)?, appearanceLabel: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to discussion") }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onSmaller) { Icon(Icons.Outlined.TextDecrease, "Smaller text") }
        IconButton(onClick = onLarger) { Icon(Icons.Outlined.TextIncrease, "Larger text") }
        IconButton(onClick = onAppearance) { Icon(Icons.Outlined.Palette, "Reader appearance: $appearanceLabel. Tap to change") }
        onOpenOriginal?.let { IconButton(onClick = it) { Icon(Icons.Outlined.OpenInBrowser, "Open original website") } }
    }
}
