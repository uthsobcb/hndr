package dev.uthsob.hndr.domain.model

import kotlinx.serialization.Serializable

enum class Feed(val label: String, val endpoint: String) {
    TOP("Top", "topstories"),
    NEW("Latest", "newstories"),
    BEST("Best", "beststories"),
    ASK("Ask HN", "askstories"),
    SHOW("Show HN", "showstories"),
    JOBS("Jobs", "jobstories"),
}

enum class SwipeDirection { SAVE, DISMISS }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ReaderAppearance { LIGHT, DARK, SEPIA }

enum class SwipeSensitivity(val label: String, val thresholdFraction: Float) {
    LOW("Firm", 0.42f), NORMAL("Balanced", 0.3f), HIGH("Light", 0.2f)
}

enum class LibraryFilter(val label: String) { ALL("All saved"), UNREAD("Unread"), READ("Read"), ARCHIVED("Archived") }

enum class LibrarySort(val label: String) {
    RECENT("Recently saved"), OLDEST("Oldest saved"), POINTS("Highest points"),
    COMMENTS("Most discussed"), PUBLISHED("Recently published")
}

@Serializable
data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val readerAppearance: ReaderAppearance = ReaderAppearance.LIGHT,
    val readerFontSize: Int = 18,
    val defaultFeed: Feed = Feed.TOP,
    /** 0 = unlimited */
    val dailyDeckSize: Int = 30,
    val showThumbnails: Boolean = true,
    val hideDismissed: Boolean = true,
    val haptics: Boolean = true,
    val swipeSensitivity: SwipeSensitivity = SwipeSensitivity.NORMAL,
    val reducedMotion: Boolean = false,
    val onboardingDone: Boolean = false,
    val libraryCompact: Boolean = false,
    val fetchMetadata: Boolean = true,
    val reminderEnabled: Boolean = false,
    /** Hour of day (0-23) for the daily reminder. */
    val reminderHour: Int = 9,
)
