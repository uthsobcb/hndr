package dev.uthsob.hndr.data.mapper

import dev.uthsob.hndr.core.common.domainOf
import dev.uthsob.hndr.core.common.isWebUrl
import dev.uthsob.hndr.core.database.StoryEntity
import dev.uthsob.hndr.data.remote.HnItemDto

private val STORY_TYPES = setOf("story", "job", "poll")

/** Null for deleted, dead, untitled or non-story items: those never become cards. */
fun HnItemDto.toStoryEntity(now: Long = System.currentTimeMillis()): StoryEntity? {
    if (deleted == true || dead == true || type !in STORY_TYPES) return null
    val title = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val safeUrl = url?.takeIf(::isWebUrl)
    return StoryEntity(
        id = id,
        title = org.jsoup.parser.Parser.unescapeEntities(title, false),
        url = safeUrl,
        domain = domainOf(safeUrl),
        author = by,
        time = time ?: 0,
        score = score ?: 0,
        comments = descendants ?: 0,
        type = type ?: "story",
        text = text,
        kids = kids.orEmpty(),
        fetchedAt = now,
    )
}
