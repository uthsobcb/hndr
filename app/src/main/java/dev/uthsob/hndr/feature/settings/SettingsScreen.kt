package dev.uthsob.hndr.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.uthsob.hndr.BuildConfig
import dev.uthsob.hndr.core.common.openWeb
import dev.uthsob.hndr.core.designsystem.ConfirmationDialog
import dev.uthsob.hndr.core.designsystem.LocalSettings
import dev.uthsob.hndr.core.designsystem.SectionLabel
import dev.uthsob.hndr.core.designsystem.fluidBackground
import dev.uthsob.hndr.core.designsystem.isSurfaceDark
import dev.uthsob.hndr.core.designsystem.rememberFluidPhase
import dev.uthsob.hndr.core.designsystem.toast
import dev.uthsob.hndr.domain.model.Feed
import dev.uthsob.hndr.domain.model.ReaderAppearance
import dev.uthsob.hndr.domain.model.SwipeSensitivity
import dev.uthsob.hndr.domain.model.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate

private data class Confirm(val title: String, val body: String, val label: String, val action: () -> Unit)

/** One accent per section so the groups are easy to tell apart at a glance. */
private object Tint {
    val appearance = Color(0xFFA855F7)
    val discovery = Color(0xFFF97316)
    val notify = Color(0xFF3B82F6)
    val fun_ = Color(0xFFEC4899)
    val data = Color(0xFF14B8A6)
    val about = Color(0xFF64748B)
}

private fun String.titleCase() = lowercase().replaceFirstChar(Char::uppercase)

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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp)) {
        item {
            HeroCard(onTap = {
                versionTaps++
                when {
                    versionTaps == 7 -> toast("You found the hidden flag: you're officially a HNDR power user.", Icons.Outlined.Celebration)
                    versionTaps in 4..6 -> toast("${7 - versionTaps} more…", null)
                }
            })
        }

        item {
            Group("Appearance") {
                SegmentedRow("Theme", Icons.Outlined.Palette, Tint.appearance, ThemeMode.entries, s.themeMode, { it.name.titleCase() }) { v -> viewModel.update { it.copy(themeMode = v) } }
                SegmentedRow("Reader", Icons.AutoMirrored.Outlined.MenuBook, Tint.appearance, ReaderAppearance.entries, s.readerAppearance, { it.name.titleCase() }) { v -> viewModel.update { it.copy(readerAppearance = v) } }
                SliderRow("Reader font size", Icons.Outlined.FormatSize, Tint.appearance, s.readerFontSize, 14..26) { v -> viewModel.update { it.copy(readerFontSize = v) } }
            }
        }

        item {
            Group("Discovery") {
                SegmentedRow("Daily deck", Icons.Outlined.Style, Tint.discovery, listOf(15, 30, 50, 0), s.dailyDeckSize, { if (it == 0) "∞" else "$it" }) { v -> viewModel.update { it.copy(dailyDeckSize = v) } }
                ChoiceRow("Default feed", Icons.Outlined.DynamicFeed, Tint.discovery, s.defaultFeed, Feed.entries, { it.label }) { v -> viewModel.update { it.copy(defaultFeed = v) } }
                ChoiceRow("Swipe sensitivity", Icons.Outlined.Swipe, Tint.discovery, s.swipeSensitivity, SwipeSensitivity.entries, { it.label }) { v -> viewModel.update { it.copy(swipeSensitivity = v) } }
                SwitchRow("Article previews", "Images and descriptions from article sites", Icons.Outlined.Image, Tint.discovery, s.fetchMetadata) { v -> viewModel.update { it.copy(fetchMetadata = v) } }
                SwitchRow("Show thumbnails", null, Icons.Outlined.Photo, Tint.discovery, s.showThumbnails) { v -> viewModel.update { it.copy(showThumbnails = v) } }
                SwitchRow("Hide dismissed stories", "Skipped stories never come back", Icons.Outlined.VisibilityOff, Tint.discovery, s.hideDismissed) { v -> viewModel.update { it.copy(hideDismissed = v) } }
                SwitchRow("Haptic feedback", null, Icons.Outlined.Vibration, Tint.discovery, s.haptics) { v -> viewModel.update { it.copy(haptics = v) } }
                SwitchRow("Reduce motion", "Simpler, shorter animations", Icons.Outlined.Animation, Tint.discovery, s.reducedMotion) { v -> viewModel.update { it.copy(reducedMotion = v) } }
                ActionRow("Show onboarding again", null, Icons.Outlined.School, Tint.discovery, onClick = onShowOnboarding)
            }
        }

        item {
            Group("Notifications") {
                SwitchRow("Daily reminder", "A nudge to check the latest stories", Icons.Outlined.NotificationsActive, Tint.notify, s.reminderEnabled) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else viewModel.setReminder(on, s.reminderHour)
                }
                if (s.reminderEnabled) {
                    SegmentedRow("Remind me at", Icons.Outlined.Schedule, Tint.notify, listOf(8, 12, 18, 21), s.reminderHour, ::hourLabel) { h -> viewModel.setReminder(true, h) }
                }
            }
        }

        item {
            Group("Just for fun") {
                ActionRow("Crack a fortune cookie", "Wisdom from the comment section", Icons.Outlined.Cookie, Tint.fun_) { info = "🥠 Your fortune" to FORTUNES.random() }
            }
        }

        item {
            Group("Data and privacy") {
                ActionRow("Export library", "Saved stories, read state and collections as JSON", Icons.Outlined.FileDownload, Tint.data) { exportJson.launch("hndr-${LocalDate.now()}.json") }
                ActionRow("Export article links", "Plain text list of titles and URLs", Icons.Outlined.Link, Tint.data) { exportLinks.launch("hndr-links-${LocalDate.now()}.txt") }
                ActionRow("Import backup", "Merges a HNDR backup into your library", Icons.Outlined.FileUpload, Tint.data) { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                ActionRow("Clear dismissed stories", "Skipped stories may appear again", Icons.Outlined.DeleteSweep, Tint.data) {
                    confirm = Confirm("Clear dismissed stories?", "Stories you skipped may show up in your deck again. Saved stories aren't affected.", "Clear", viewModel::clearDismissed)
                }
                ActionRow("Clear reading history", null, Icons.Outlined.History, Tint.data) {
                    confirm = Confirm("Clear reading history?", "Your recently viewed list will be emptied.", "Clear", viewModel::clearHistory)
                }
                ActionRow("Clear cached content", "Feeds, unsaved stories, previews and images", Icons.Outlined.CleaningServices, Tint.data) {
                    confirm = Confirm("Clear cached content?", "Cached feeds and images will be downloaded again when needed. Your library is kept.", "Clear", viewModel::clearCache)
                }
                ActionRow("Privacy", "What's stored and what goes over the network", Icons.Outlined.PrivacyTip, Tint.data) { info = "Privacy" to PRIVACY }
            }
        }

        item {
            Group("About") {
                ActionRow("Hacker News", "news.ycombinator.com", Icons.Outlined.Newspaper, Tint.about, external = true) { context.openWeb("https://news.ycombinator.com/") }
                ActionRow("Attribution", "Content from the official Hacker News API", Icons.Outlined.Code, Tint.about, external = true) { context.openWeb("https://github.com/HackerNews/API") }
                if (BuildConfig.REPO_URL.isNotBlank()) ActionRow("Source code", BuildConfig.REPO_URL, Icons.Outlined.Code, Tint.about, external = true) { context.openWeb(BuildConfig.REPO_URL) }
                ActionRow("Open-source licenses", null, Icons.Outlined.Gavel, Tint.about) { info = "Open-source licenses" to LICENSES }
            }
        }

        item {
            Group("Danger zone", danger = true) {
                ActionRow("Reset all data", "Deletes your library, collections, history and settings", Icons.Outlined.DeleteForever, MaterialTheme.colorScheme.error, destructive = true) {
                    confirm = Confirm("Reset HNDR?", "This permanently deletes your saved stories, collections, swipe and reading history, and settings. Export a backup first if you want to keep anything.", "Reset everything", viewModel::resetAll)
                }
            }
        }

        item { CreditCard { context.openWeb("https://uthsob.dev") } }

        item {
            Text(
                "HNDR is an independent Hacker News client. It is not affiliated with, endorsed by or sponsored by Hacker News or Y Combinator.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
            )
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

/** App identity at the top: logo wordmark on the same fluid colour as the deck cards. Tapping it is the easter egg. */
@Composable
private fun HeroCard(onTap: () -> Unit) {
    val phase = rememberFluidPhase(animate = !LocalSettings.current.reducedMotion)
    val dark = isSurfaceDark()
    Surface(
        onClick = onTap,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fluidBackground(7L, phase, dark).padding(horizontal = 24.dp, vertical = 28.dp)) {
            Text(
                buildAnnotatedString {
                    append("HN")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("DR") }
                },
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(4.dp))
            Text("Settings", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            Text(
                "Version ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun CreditCard(onClick: () -> Unit) {
    val dark = isSurfaceDark()
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
    ) {
        Row(Modifier.fluidBackground(42L, { 0.3f }, dark).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Outlined.Favorite, Tint.fun_)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Built by Uthsob", style = MaterialTheme.typography.titleMedium)
                Text("uthsob.dev", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open uthsob.dev", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A titled, rounded card holding a section's rows. */
@Composable
private fun Group(title: String, danger: Boolean = false, content: @Composable () -> Unit) = Column {
    SectionLabel(
        title,
        Modifier.padding(start = 8.dp, top = 28.dp, bottom = 8.dp),
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (danger) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (danger) MaterialTheme.colorScheme.error.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) { content() }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Box(Modifier.size(36.dp).background(tint.copy(alpha = 0.15f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
    }
}

@Composable
private fun RowShell(icon: ImageVector, tint: Color, modifier: Modifier, trailing: @Composable () -> Unit = {}, body: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { body() }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun Titles(title: String, subtitle: String?, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
    subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun ActionRow(title: String, subtitle: String?, icon: ImageVector, tint: Color, destructive: Boolean = false, external: Boolean = false, onClick: () -> Unit) {
    RowShell(icon, tint, Modifier.clickable(onClick = onClick), trailing = {
        Icon(
            if (external) Icons.AutoMirrored.Outlined.OpenInNew else Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
            Modifier.size(if (external) 18.dp else 22.dp), tint = MaterialTheme.colorScheme.outline,
        )
    }) { Titles(title, subtitle, if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, icon: ImageVector, tint: Color, checked: Boolean, onChange: (Boolean) -> Unit) {
    RowShell(icon, tint, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), trailing = { Switch(checked, onCheckedChange = null) }) {
        Titles(title, subtitle)
    }
}

/** Short option lists are picked inline with one tap. */
@Composable
private fun <T> SegmentedRow(title: String, icon: ImageVector, tint: Color, options: List<T>, value: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        RowShell(icon, tint, Modifier) { Titles(title, null) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 66.dp, end = 16.dp)) {
            options.forEachIndexed { i, o ->
                SegmentedButton(
                    selected = o == value, onClick = { onSelect(o) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    icon = {},
                ) { Text(label(o), maxLines = 1, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(title: String, icon: ImageVector, tint: Color, value: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    RowShell(icon, tint, Modifier.clickable { open = true }, trailing = {
        Text(label(value), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }) { Titles(title, null) }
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
private fun SliderRow(title: String, icon: ImageVector, tint: Color, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        RowShell(icon, tint, Modifier, trailing = {
            Text("${local.toInt()} sp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }) { Titles(title, null) }
        Slider(
            local, { local = it }, valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1,
            onValueChangeFinished = { onChange(local.toInt()) },
            modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        )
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
