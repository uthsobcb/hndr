package com.hackerdeck.data.repository

import com.hackerdeck.core.common.isWebUrl
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAt: Long,
    val stories: List<BackupStory>,
    val collections: List<BackupCollection> = emptyList(),
) {
    companion object { const val FORMAT = "hackerdeck-backup" }
}

@Serializable
data class BackupStory(
    val id: Long,
    val title: String,
    val url: String? = null,
    val author: String? = null,
    val time: Long = 0,
    val score: Int = 0,
    val comments: Int = 0,
    val type: String = "story",
    val text: String? = null,
    val savedAt: Long,
    val isRead: Boolean = false,
    val isArchived: Boolean = false,
)

@Serializable
data class BackupCollection(val name: String, val createdAt: Long = 0, val storyIds: List<Long> = emptyList())

class InvalidBackupException(message: String) : Exception(message)

object BackupCodec {
    const val MAX_BYTES = 20 * 1024 * 1024
    private const val MAX_STORIES = 50_000
    private const val MAX_COLLECTIONS = 1_000
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    /**
     * Parses and validates untrusted backup JSON. Malformed structure fails the whole import;
     * individually bad fields are normalized (invalid URLs dropped, text truncated).
     */
    fun decode(raw: String): Backup {
        if (raw.length > MAX_BYTES) throw InvalidBackupException("This file is too large to be a HackerDeck backup.")
        val backup = runCatching { json.decodeFromString(Backup.serializer(), raw) }
            .getOrElse { throw InvalidBackupException("This file isn't a valid HackerDeck backup.") }
        if (backup.format != Backup.FORMAT) throw InvalidBackupException("This file isn't a HackerDeck backup.")
        if (backup.version !in 1..1) throw InvalidBackupException("This backup was made by a newer version of HackerDeck.")
        if (backup.stories.size > MAX_STORIES || backup.collections.size > MAX_COLLECTIONS) throw InvalidBackupException("This backup has more entries than HackerDeck supports.")
        val stories = backup.stories
            .filter { it.id > 0 && it.title.isNotBlank() }
            .distinctBy { it.id }
            .map {
                it.copy(
                    title = it.title.trim().take(500),
                    url = it.url?.takeIf(::isWebUrl),
                    author = it.author?.take(100),
                    text = it.text?.take(100_000),
                    type = it.type.takeIf { t -> t in setOf("story", "job", "poll") } ?: "story",
                    score = it.score.coerceAtLeast(0),
                    comments = it.comments.coerceAtLeast(0),
                )
            }
        val ids = stories.map { it.id }.toSet()
        val collections = backup.collections
            .map { it.copy(name = it.name.trim().take(60), storyIds = it.storyIds.filter(ids::contains).distinct()) }
            .filter { it.name.isNotEmpty() }
            .distinctBy { it.name.lowercase() }
        return backup.copy(stories = stories, collections = collections)
    }
}
