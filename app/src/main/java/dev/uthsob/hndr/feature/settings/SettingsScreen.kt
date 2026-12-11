package dev.uthsob.hndr.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.uthsob.hndr.BuildConfig
import dev.uthsob.hndr.core.common.openWeb
import dev.uthsob.hndr.core.designsystem.AppTopBar
import dev.uthsob.hndr.core.designsystem.ConfirmationDialog
import dev.uthsob.hndr.core.designsystem.SectionLabel
import dev.uthsob.hndr.core.designsystem.toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.ui.graphics.vector.ImageVector
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.ReaderAppearance
import dev.uthsob.hndr.domain.model.SwipeSensitivity
import dev.uthsob.hndr.domain.model.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class Confirm(val title: String, val body: String, val label: String, val action: () -> Unit)

@Composable
fun SettingsScreen(snackbar: SnackbarHostState, onShowOnboarding: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var info by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { launch { snackbar.toast(it) } } }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(viewModel::exportJson) }
    val exportLinks = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(viewModel::exportLinks) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::import) }
    val scope = rememberCoroutineScope()
    val toast = { msg: String, icon: ImageVector? -> scope.launch { snackbar.toast(msg, icon) }; Unit }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setReminder(true, s.reminderHour)
        else toast("Allow notifications in system settings to get reminders", Icons.Outlined.NotificationsOff)
    }
    var versionTaps by remember { mutableIntStateOf(0) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { AppTopBar("Settings") }

        item { Section("Appearance") }
        item {
            ChoiceRow("Theme", s.themeMode, ThemeMode.entries, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { v -> viewModel.update { it.copy(themeMode = v) } }
            ChoiceRow("Reader appearance", s.readerAppearance, ReaderAppearance.entries, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { v -> viewModel.update { it.copy(readerAppearance = v) } }
            SliderRow("Reader font size", s.readerFontSize, 14..26) { v -> viewModel.update { it.copy(readerFontSize = v) } }
        }

        item { Section("Discovery") }
        item {
            ChoiceRow("Default feed", s.defaultFeed, Feed.entries, { it.label }) { v -> viewModel.update { it.copy(defaultFeed = v) } }
            ChoiceRow("Daily deck", s.dailyDeckSize, listOf(15, 30, 50, 0), { if (it == 0) "Unlimited" else "$it stories" }) { v -> viewModel.update { it.copy(dailyDeckSize = v) } }
            ChoiceRow("Swipe sensitivity", s.swipeSensitivity, SwipeSensitivity.entries, { it.label }) { v -> viewModel.update { it.copy(swipeSensitivity = v) } }
            SwitchRow("Article previews", "Fetch images and descriptions from article sites", s.fetchMetadata) { v -> viewModel.update { it.copy(fetchMetadata = v) } }
            SwitchRow("Show thumbnails", null, s.showThumbnails) { v -> viewModel.update { it.copy(showThumbnails = v) } }
            SwitchRow("Hide dismissed stories", "Skipped stories never come back to the deck", s.hideDismissed) { v -> viewModel.update { it.copy(hideDismissed = v) } }
            SwitchRow("Haptic feedback", null, s.haptics) { v -> viewModel.update { it.copy(haptics = v) } }
            SwitchRow("Reduce motion", "Simpler, shorter animations", s.reducedMotion) { v -> viewModel.update { it.copy(reducedMotion = v) } }
            ActionRow("Show onboarding again", null, onClick = onShowOnboarding)
        }

        item { Section("Notifications") }
        item {
            SwitchRow("Daily reminder", "A nudge to check the latest stories", s.reminderEnabled) { on ->
                if (on && Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else viewModel.setReminder(on, s.reminderHour)
            }
            if (s.reminderEnabled) {
                ChoiceRow("Remind me at", s.reminderHour, listOf(8, 12, 18, 21), ::hourLabel) { h -> viewModel.setReminder(true, h) }
            }
        }

        item { Section("Just for fun") }
        item {
            ActionRow("Crack a fortune cookie", "Wisdom from the comment section") { info = "Your fortune" to FORTUNES.random() }
        }

        item { Section("Data and privacy") }
        item {
            ActionRow("Export library (JSON)", "Saved stories, read state and collections") { exportJson.launch("hndr-${LocalDate.now()}.json") }
            ActionRow("Export article links", "Plain text list of titles and URLs") { exportLinks.launch("hndr-links-${LocalDate.now()}.txt") }
            ActionRow("Import backup", "Merges a HNDR JSON backup into your library") { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            ActionRow("Clear dismissed stories", "Skipped stories may appear again") {
                confirm = Confirm("Clear dismissed stories?", "Stories you skipped may show up in your deck again. Saved stories aren't affected.", "Clear", viewModel::clearDismissed)
            }
            ActionRow("Clear reading history", null) {
                confirm = Confirm("Clear reading history?", "Your recently viewed list will be emptied.", "Clear", viewModel::clearHistory)
            }
            ActionRow("Clear cached content", "Feeds, unsaved stories, previews and images") {
                confirm = Confirm("Clear cached content?", "Cached feeds and images will be downloaded again when needed. Your library is kept.", "Clear", viewModel::clearCache)
            }
            ActionRow("Reset all data", "Deletes your library, collections, history and settings", destructive = true) {
                confirm = Confirm("Reset HNDR?", "This permanently deletes your saved stories, collections, swipe and reading history, and settings. Export a backup first if you want to keep anything.", "Reset everything", viewModel::resetAll)
            }
            ActionRow("Privacy", null) { info = "Privacy" to PRIVACY }
        }

        item { Section("About") }
        item {
            ActionRow("Version", BuildConfig.VERSION_NAME) {
                versionTaps++
                when {
                    versionTaps == 7 -> toast("You found the hidden flag: you're officially a HNDR power user.", Icons.Outlined.Celebration)
                    versionTaps in 4..6 -> toast("${7 - versionTaps} more…", null)
                }
            }
            ActionRow("Hacker News", "news.ycombinator.com") { context.openWeb("https://news.ycombinator.com/") }
            ActionRow("Attribution", "Stories and comments come from the official Hacker News API") { context.openWeb("https://github.com/HackerNews/API") }
            if (BuildConfig.REPO_URL.isNotBlank()) ActionRow("Source code", BuildConfig.REPO_URL) { context.openWeb(BuildConfig.REPO_URL) }
            ActionRow("Open-source licenses", null) { info = "Open-source licenses" to LICENSES }
            Text(
                "HNDR is an independent Hacker News client. It is not affiliated with, endorsed by or sponsored by Hacker News or Y Combinator.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }

        item { Section("Credits") }
        item {
            ActionRow("Built by Uthsob", "uthsob.dev") { context.openWeb("https://uthsob.dev") }
        }
    }

    confirm?.let { c -> ConfirmationDialog(c.title, c.body, c.label, onConfirm = c.action, onDismiss = { confirm = null }) }
    info?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(title) },
            text = { Text(body, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { info = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun Section(title: String) = SectionLabel(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 6.dp))

@Composable
private fun ActionRow(title: String, subtitle: String?, destructive: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceRow(title: String, value: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ActionRow(title, label(value)) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column {
                options.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().selectable(o == value, role = Role.RadioButton) { onSelect(o); open = false }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(o == value, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label(o))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
    )
}

@Composable
private fun SliderRow(title: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${local.toInt()} sp", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            local, { local = it }, valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1,
            onValueChangeFinished = { onChange(local.toInt()) },
        )
        Spacer(Modifier.height(4.dp))
    }
}

private fun hourLabel(h: Int) = when {
    h == 0 -> "12 AM"
    h < 12 -> "$h AM"
    h == 12 -> "12 PM"
    else -> "${h - 12} PM"
}

private val FORTUNES = listOf(
    "There are two hard things in computer science: cache invalidation, naming things, and off-by-one errors.",
    "It works on my machine. Ship the machine.",
    "The best code is the code you never wrote.",
    "A week of coding can save you an hour of planning.",
    "Every \"Show HN\" was once a weekend project someone almost didn't post.",
    "Premature optimization is the root of all evil. Mature optimization is just evil.",
    "Your side project will be done in two weeks. It has been two weeks for three years.",
    "Read the comments before the article. That's where the real article is.",
    "Somewhere, a legacy system you wrote is still running. Be kind to your past self.",
    "Weeks of debugging can save you hours of reading the docs.",
)

private val PRIVACY = """
HNDR has no accounts, ads, analytics or tracking identifiers, and no server of its own.

Your saved stories, collections, swipe history, reading history and settings are stored only on this device. They're excluded from cloud backup; use Export to keep a copy.

To show stories, the app talks to the official Hacker News API (hacker-news.firebaseio.com). With "Article previews" on, it also fetches the linked article page to read its title image and description, and loads images and icons from those sites. Opening an article loads it in your browser.

Those services see normal network information such as your IP address and that a request was made, just as when you visit them in a browser. HNDR doesn't make you anonymous.

The preview fetcher never sends cookies or credentials, refuses non-web links and private or local network addresses, and stops after a small amount of data.
""".trimIndent()

private val LICENSES = """
Android Jetpack (Compose, Room, Navigation, DataStore, Lifecycle, Browser, SplashScreen) — Apache License 2.0
Kotlin, kotlinx.coroutines, kotlinx.serialization — Apache License 2.0
Dagger / Hilt — Apache License 2.0
Retrofit, OkHttp — Apache License 2.0
Coil — Apache License 2.0
jsoup — MIT License
Material Icons — Apache License 2.0

Hacker News content is provided by the official Hacker News API and remains the property of its authors.
""".trimIndent()
