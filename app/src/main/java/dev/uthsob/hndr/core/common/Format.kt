package dev.uthsob.hndr.core.common

import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun domainOf(url: String?): String? = runCatching {
    URI(url ?: return null).host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
}.getOrNull()

fun isWebUrl(url: String?): Boolean = runCatching {
    val uri = URI(url ?: return false)
    (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
}.getOrDefault(false)

/** [epochSeconds] → "5m", "3h", "2d", or a date for older items. */
fun relativeTime(epochSeconds: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diff = (nowMillis / 1000 - epochSeconds).coerceAtLeast(0)
    return when {
        diff < 60 -> "just now"
        diff < 3600 -> "${diff / 60}m ago"
        diff < 86_400 -> "${diff / 3600}h ago"
        diff < 86_400 * 30 -> "${diff / 86_400}d ago"
        else -> shortDate(epochSeconds * 1000)
    }
}

fun shortDate(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

fun longDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

/** Minutes at ~230 wpm; null below 150 words, where an estimate is noise. */
fun readingMinutes(wordCount: Int): Int? = if (wordCount < 150) null else maxOf(1, (wordCount + 229) / 230)

fun hnItemUrl(id: Long) = "https://news.ycombinator.com/item?id=$id"
fun hnUserUrl(name: String) = "https://news.ycombinator.com/user?id=$name"
