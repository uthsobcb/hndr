package dev.uthsob.hndr.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.core.designsystem.rememberHaptics
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.feature.discover.StoryCardStack
import dev.uthsob.hndr.feature.discover.SwipeActionBar
import dev.uthsob.hndr.feature.discover.SwipeDir
import dev.uthsob.hndr.feature.discover.rememberCardStackState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    fun complete(then: () -> Unit) = viewModelScope.launch { settings.update { it.copy(onboardingDone = true) }; then() }
}

/** Tutorial cards only — clearly labelled samples, never shown outside onboarding. */
private fun sampleCards() = listOf(
    "Sample card: swipe right to save it to your library",
    "Sample card: swipe left to skip it for good",
    "Sample card: swipe up, or tap, to open the discussion",
).mapIndexed { i, title ->
    StoryEntity(-(i + 1L), title, null, "tutorial", "hackerdeck", 0, 0, 0, "story", null, emptyList(), 0)
}

@Composable
fun OnboardingScreen(onDone: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val finish = { viewModel.complete(onDone); Unit }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(
                        Modifier.height(4.dp).width(if (i == pager.currentPage) 22.dp else 8.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
            TextButton(onClick = finish) { Text("Skip") }
        }
        HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = pager.currentPage != 1) { page ->
            when (page) {
                0 -> IntroPage()
                1 -> GesturePage()
                else -> PrivacyPage()
            }
        }
        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
            if (pager.currentPage < 2) {
                Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(52.dp)) { Text("Continue") }
            } else {
                Button(onClick = finish, modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(52.dp)) { Text("Start discovering") }
            }
        }
    }
}

@Composable
private fun Headline(text: String, body: String) {
    Text(text, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(14.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun IntroPage() {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
            IllustrationCard(-9f, 0.55f, Modifier.padding(end = 40.dp))
            IllustrationCard(6f, 0.8f, Modifier.padding(start = 30.dp))
            IllustrationCard(-2f, 1f, Modifier, accent = true)
        }
        Spacer(Modifier.height(40.dp))
        Headline("Your next great read is one swipe away.", "HNDR turns Hacker News into a deck of cards. Keep what matters, skip what doesn't.")
    }
}

/** Abstract card: bars stand in for text so the illustration never pretends to be real content. */
@Composable
private fun IllustrationCard(rotation: Float, alpha: Float, modifier: Modifier, accent: Boolean = false) {
    Surface(
        modifier.size(190.dp, 230.dp).rotate(rotation),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = alpha),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (accent) 8.dp else 0.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(56.dp, 8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.size(24.dp, 3.dp).clip(CircleShape).background(if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            repeat(3) { i -> Box(Modifier.fillMaxWidth(if (i == 2) 0.6f else 1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f * alpha))) }
        }
    }
}

@Composable
private fun GesturePage() {
    var cards by remember { mutableStateOf(sampleCards()) }
    var feedback by remember { mutableStateOf("Try it: drag the card") }
    var round by remember { mutableIntStateOf(0) }
    val stack = rememberCardStackState()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Make it yours", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("← Skip", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Save →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("↑ Explore", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            StoryCardStack(
                stories = cards, metadata = emptyMap(), state = stack,
                onSwiped = { story, dir ->
                    when (dir) {
                        SwipeDir.RIGHT -> { haptics.confirm(); feedback = "Saved. It would be waiting in your library." }
                        SwipeDir.LEFT -> { haptics.tick(); feedback = "Skipped. It won't come back." }
                        SwipeDir.UP -> feedback = "That opens the story and its discussion."
                    }
                    if (dir != SwipeDir.UP) {
                        cards = cards.filterNot { it.id == story.id }.ifEmpty { round++; sampleCards() }
                    }
                },
                onOpen = { feedback = "Tapping opens the story and its discussion." },
                modifier = Modifier.fillMaxWidth().height(360.dp),
            )
        }
        AnimatedContent(feedback, label = "fb") {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        SwipeActionBar(
            onSkip = { scope.launch { stack.swipe(SwipeDir.LEFT) } }, onUndo = {}, onSave = { scope.launch { stack.swipe(SwipeDir.RIGHT) } },
            canUndo = false, enabled = true, modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun PrivacyPage() {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center) {
        Headline(
            "Ready to explore.",
            "No account, no tracking. Your saved stories, collections and reading activity stay on this device.",
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "Stories come straight from the official Hacker News API. Like any app on the internet, the sites you load can see your network address.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
