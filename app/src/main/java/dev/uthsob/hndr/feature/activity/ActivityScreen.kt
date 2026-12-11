package dev.uthsob.hndr.feature.activity

import dev.uthsob.hndr.domain.model.swipeStreak
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.Lifecycle
import dev.uthsob.hndr.core.common.relativeTime
import dev.uthsob.hndr.core.database.DomainCount
import dev.uthsob.hndr.core.database.RecentlyViewed
import dev.uthsob.hndr.core.designsystem.AppTopBar
import dev.uthsob.hndr.core.designsystem.LocalHackerDeckColors
import dev.uthsob.hndr.core.designsystem.SectionLabel
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.domain.model.DayActivity
import dev.uthsob.hndr.domain.model.dailyHistory
import dev.uthsob.hndr.domain.model.dayBounds
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class ActivityStats(
    val discovered: Int = 0,
    val saved: Int = 0,
    val skipped: Int = 0,
    val read: Int = 0,
    val savedTotal: Int = 0,
    val week: List<DayActivity> = emptyList(),
    val streak: Int = 0,
) {
    /** Share of saved stories marked read; null before anything is saved. */
    val completion: Int? get() = if (savedTotal == 0) null else (read * 100 / savedTotal)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActivityViewModel @Inject constructor(library: LibraryRepository) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())
    fun onResume() { today.value = LocalDate.now() }

    val stats = today.flatMapLatest { date ->
        val zone = ZoneId.systemDefault()
        // ponytail: streaks are counted over the last year of swipes; a longer streak shows as 366.
        val yearStart = dayBounds(date.minusDays(365), zone).first
        combine(
            library.swipeCounts(0, Long.MAX_VALUE),
            library.readCount(),
            library.savedCount(),
            library.swipeEventsSince(yearStart),
        ) { all, read, savedTotal, events ->
            ActivityStats(
                all.saved + all.skipped, all.saved, all.skipped, read, savedTotal,
                week = dailyHistory(events, date, zone),
                streak = swipeStreak(events.map { it.timestamp }, date, zone),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val recent = library.recentlyViewed(8).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val domains = library.topDomains(5).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun ActivityScreen(onOpenStory: (Long) -> Unit, viewModel: ActivityViewModel = hiltViewModel()) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val domains by viewModel.domains.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { AppTopBar("Activity", subtitle = "Recorded on this device only") }
        val s = stats ?: return@LazyColumn
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    if (s.discovered == 0) "Nothing discovered yet." else "You've considered ${s.discovered} stories and kept ${s.saved}.",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(12.dp))
                StreakPill(s.streak)
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BigStat("${s.saved}", "saved")
                    BigStat("${s.skipped}", "skipped")
                    BigStat("${s.read}", "read")
                    BigStat(s.completion?.let { "$it%" } ?: "—", "of saved read")
                }
            }
        }
        item {
            Column(Modifier.padding(20.dp)) {
                SectionLabel("Last seven days")
                Spacer(Modifier.height(16.dp))
                WeekChart(s.week)
            }
        }
        if (s.week.any { it.total > 0 }) item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                s.week.asReversed().filter { it.total > 0 }.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(dayLabel(d.date), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${d.saved} saved · ${d.skipped} skipped", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (domains.isNotEmpty()) {
            item { SectionLabel("Most saved sites", Modifier.padding(start = 20.dp, top = 28.dp, bottom = 8.dp)) }
            items(domains, key = { "d" + it.domain }) { DomainRow(it, domains.first().count) }
        }
        if (recent.isNotEmpty()) {
            item { SectionLabel("Recently viewed", Modifier.padding(start = 20.dp, top = 28.dp, bottom = 4.dp)) }
            items(recent, key = { "r" + it.story.id }) { RecentRow(it) { onOpenStory(it.story.id) } }
        }
    }
}

@Composable
private fun StreakPill(streak: Int) {
    val text = when (streak) {
        0 -> "Swipe a story today to start a streak"
        1 -> "🔥 1-day streak. Come back tomorrow"
        else -> "🔥 $streak-day streak"
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (streak > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(if (streak > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun BigStat(value: String, label: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun dayLabel(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Today"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
}

/** Stacked bars: saved (accent) over skipped (neutral). Legend uses text, not only color. */
@Composable
private fun WeekChart(week: List<DayActivity>) {
    val saved = MaterialTheme.colorScheme.primary
    val skipped = MaterialTheme.colorScheme.surfaceContainerHighest
    val max = (week.maxOfOrNull { it.total } ?: 0).coerceAtLeast(1)
    val description = week.joinToString("; ") { "${dayLabel(it.date)}: ${it.saved} saved, ${it.skipped} skipped" }
    Column(Modifier.semantics { contentDescription = "Seven day activity. $description" }) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val gap = 10.dp.toPx()
            val barW = (size.width - gap * (week.size - 1)) / week.size
            val r = CornerRadius(4.dp.toPx())
            week.forEachIndexed { i, d ->
                val x = i * (barW + gap)
                val total = d.total.toFloat() / max * size.height
                val savedH = d.saved.toFloat() / max * size.height
                drawRoundRect(skipped, Offset(x, size.height - total.coerceAtLeast(3.dp.toPx())), Size(barW, total.coerceAtLeast(3.dp.toPx())), r)
                if (savedH > 0) drawRoundRect(saved, Offset(x, size.height - savedH), Size(barW, savedH), r)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            week.forEach { d ->
                Text(
                    d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(saved); Text(" Saved   ", style = MaterialTheme.typography.labelMedium)
            LegendDot(skipped); Text(" Skipped", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color) =
    Spacer(Modifier.size(10.dp).clip(CircleShape).background(color))

@Composable
private fun DomainRow(d: DomainCount, max: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d.domain, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        val fraction = d.count.toFloat() / max
        Spacer(Modifier.weight(fraction.coerceAtLeast(0.02f)).height(6.dp).clip(CircleShape).background(LocalHackerDeckColors.current.link.copy(alpha = 0.7f)))
        Spacer(Modifier.weight((1 - fraction).coerceAtLeast(0.001f)))
        Text("  ${d.count}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentRow(r: RecentlyViewed, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(r.story.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${r.story.domain ?: "news.ycombinator.com"} · viewed ${relativeTime(r.openedAt / 1000)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
