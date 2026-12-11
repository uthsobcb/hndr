package dev.uthsob.hndr

import dev.uthsob.hndr.core.database.SwipeEvent
import dev.uthsob.hndr.core.network.AddressGuard
import dev.uthsob.hndr.data.mapper.toStoryEntity
import dev.uthsob.hndr.data.metadata.ArticleExtractor
import dev.uthsob.hndr.data.metadata.MetadataParser
import dev.uthsob.hndr.data.remote.HnItemDto
import dev.uthsob.hndr.data.remote.hnJson
import dev.uthsob.hndr.data.repository.Backup
import dev.uthsob.hndr.data.repository.BackupCodec
import dev.uthsob.hndr.data.repository.BackupCollection
import dev.uthsob.hndr.data.repository.BackupStory
import dev.uthsob.hndr.data.repository.InvalidBackupException
import dev.uthsob.hndr.domain.model.DailyDeckStatus
import dev.uthsob.hndr.domain.model.dailyHistory
import dev.uthsob.hndr.domain.model.dayBounds
import dev.uthsob.hndr.domain.model.swipeStreak
import dev.uthsob.hndr.domain.model.unseenIds
import dev.uthsob.hndr.feature.comments.CommentRow
import dev.uthsob.hndr.feature.comments.CommentTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.time.LocalDate
import java.time.ZoneId

class MapperTest {
    @Test fun mapsStoryFields() {
        val dto = hnJson.decodeFromString<HnItemDto>(
            """{"id":8863,"type":"story","by":"dhouston","time":1175714200,"title":"My YC app: Dropbox &amp; more","url":"https://www.getdropbox.com/u/2/screencast.html","score":104,"descendants":71,"kids":[9224,8917],"unknownField":1}"""
        )
        val e = dto.toStoryEntity(now = 5)!!
        assertEquals("My YC app: Dropbox & more", e.title)
        assertEquals("getdropbox.com", e.domain)
        assertEquals(71, e.comments)
        assertEquals(listOf(9224L, 8917L), e.kids)
        assertEquals(5L, e.fetchedAt)
    }

    @Test fun handlesMissingFieldsAndRejectsNonStories() {
        assertNull(HnItemDto(1, type = "comment", text = "hi").toStoryEntity())
        assertNull(HnItemDto(2, type = "story", title = "x", deleted = true).toStoryEntity())
        assertNull(HnItemDto(3, type = "story", title = "x", dead = true).toStoryEntity())
        assertNull(HnItemDto(4, type = "story", title = "  ").toStoryEntity())
        val ask = HnItemDto(5, type = "story", title = "Ask HN: anything?", text = "<p>body").toStoryEntity()!!
        assertNull(ask.url); assertNull(ask.domain); assertEquals(0, ask.score); assertTrue(ask.isTextOnly)
        val job = HnItemDto(6, type = "job", title = "We're hiring").toStoryEntity()!!
        assertEquals("job", job.type)
    }

    @Test fun dropsUnsafeUrls() {
        val e = HnItemDto(7, type = "story", title = "x", url = "javascript:alert(1)").toStoryEntity()!!
        assertNull(e.url)
    }
}

class DeckLogicTest {
    @Test fun unseenPreservesOrderAndDropsExcludedAndDuplicates() {
        assertEquals(listOf(5L, 3L, 9L), unseenIds(listOf(5, 1, 3, 5, 9, 2), excluded = setOf(1), queued = setOf(2)))
    }

    @Test fun dailyDeckStatus() {
        val s = DailyDeckStatus(size = 30, swipedToday = 30, savedToday = 4, skippedToday = 26, continued = false)
        assertTrue(s.isComplete); assertEquals(0, s.remaining)
        assertFalse(s.copy(continued = true).isComplete)
        assertFalse(s.copy(swipedToday = 29).isComplete)
        assertEquals(1, s.copy(swipedToday = 29).remaining)
        val unlimited = s.copy(size = 0, swipedToday = 500)
        assertFalse(unlimited.isComplete); assertNull(unlimited.remaining)
    }

    @Test fun dayBoundsHandleDst() {
        val ny = ZoneId.of("America/New_York")
        val (start, end) = dayBounds(LocalDate.of(2026, 3, 8), ny) // spring forward
        assertEquals(23 * 3_600_000L, end - start)
        val (s2, e2) = dayBounds(LocalDate.of(2026, 11, 1), ny) // fall back
        assertEquals(25 * 3_600_000L, e2 - s2)
    }

    @Test fun dailyHistoryBucketsByLocalDayAcrossMidnight() {
        val zone = ZoneId.of("Asia/Dhaka")
        val today = LocalDate.of(2026, 12, 11)
        val (todayStart, _) = dayBounds(today, zone)
        val events = listOf(
            SwipeEvent(todayStart - 1, "SAVE"), // 23:59:59.999 yesterday
            SwipeEvent(todayStart, "DISMISS"), // midnight today
            SwipeEvent(todayStart + 1000, "SAVE"),
        )
        val week = dailyHistory(events, today, zone)
        assertEquals(7, week.size)
        assertEquals(today, week.last().date)
        assertEquals(1, week.last().saved); assertEquals(1, week.last().skipped)
        assertEquals(1, week[5].saved); assertEquals(0, week[5].skipped)
    }
}

class BackupCodecTest {
    private val sample = Backup(
        exportedAt = 1,
        stories = listOf(
            BackupStory(1, "One", "https://a.com", savedAt = 10, isRead = true),
            BackupStory(2, "Two", "file:///etc/passwd", savedAt = 20),
        ),
        collections = listOf(BackupCollection("Reading", 5, listOf(1, 2, 999))),
    )

    @Test fun roundTripsAndSanitizes() {
        val decoded = BackupCodec.decode(BackupCodec.encode(sample))
        assertEquals(2, decoded.stories.size)
        assertTrue(decoded.stories[0].isRead)
        assertNull("non-web URL must be dropped", decoded.stories[1].url)
        assertEquals("refs to missing stories are dropped", listOf(1L, 2L), decoded.collections.single().storyIds)
    }

    @Test(expected = InvalidBackupException::class) fun rejectsGarbage() { BackupCodec.decode("{not json") }

    @Test(expected = InvalidBackupException::class) fun rejectsOtherFormats() { BackupCodec.decode("""{"format":"pocket","exportedAt":1,"stories":[]}""") }

    @Test(expected = InvalidBackupException::class) fun rejectsNewerVersions() {
        BackupCodec.decode(BackupCodec.encode(sample.copy(version = 2)))
    }

    @Test fun dropsInvalidEntries() {
        val bad = sample.copy(stories = sample.stories + BackupStory(-1, "neg", savedAt = 1) + BackupStory(3, "  ", savedAt = 1) + BackupStory(1, "dup", savedAt = 1))
        assertEquals(listOf(1L, 2L), BackupCodec.decode(BackupCodec.encode(bad)).stories.map { it.id })
    }
}

class MetadataParserTest {
    @Test fun parsesOpenGraphAndResolvesRelativeUrls() {
        val html = """<html><head>
            <meta property="og:image" content="/img/cover.png">
            <meta property="og:description" content="  A   long enough description of the article &amp; its contents.  ">
            <link rel="icon" href="favicon-32.png">
            </head><body></body></html>"""
        val m = MetadataParser.parse(html, "https://blog.example.com/posts/1")
        assertEquals("https://blog.example.com/img/cover.png", m.imageUrl)
        assertEquals("A long enough description of the article & its contents.", m.description)
        assertEquals("https://blog.example.com/posts/favicon-32.png", m.faviconUrl)
    }

    @Test fun fallsBackToTwitterAndMetaDescriptionAndFaviconIco() {
        val html = """<meta name="twitter:image" content="https://cdn.example.com/t.jpg"><meta name="description" content="Plain meta description here, long enough.">"""
        val m = MetadataParser.parse(html, "https://example.com/a")
        assertEquals("https://cdn.example.com/t.jpg", m.imageUrl)
        assertEquals("Plain meta description here, long enough.", m.description)
        assertEquals("https://example.com/favicon.ico", m.faviconUrl)
    }

    @Test fun ignoresNonWebImageSchemes() {
        val m = MetadataParser.parse("""<meta property="og:image" content="javascript:alert(1)">""", "https://example.com/")
        assertNull(m.imageUrl)
    }

    @Test fun extractorRequiresRealArticleText() {
        assertNull(ArticleExtractor.extract("<html><body><p>Too short.</p></body></html>", "https://example.com"))
        val para = "<p>" + "word ".repeat(120) + "</p>"
        val html = "<html><body><nav>menu</nav><article><h1>T</h1>$para$para<script>evil()</script></article></body></html>"
        val a = ArticleExtractor.extract(html, "https://example.com")!!
        assertTrue(a.wordCount >= 200)
        assertFalse(a.html.contains("script")); assertFalse(a.html.contains("menu"))
    }
}

class AddressGuardTest {
    private fun ip(s: String) = InetAddress.getByName(s)

    @Test fun blocksLocalAndPrivate() {
        listOf("127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0", "100.64.0.1", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1", "224.0.0.1")
            .forEach { assertFalse(it, AddressGuard.isPublic(ip(it))) }
    }

    @Test fun allowsPublic() {
        listOf("1.1.1.1", "93.184.216.34", "2606:4700:4700::1111").forEach { assertTrue(it, AddressGuard.isPublic(ip(it))) }
    }
}

class CommentTreeTest {
    private fun dto(id: Long, kids: List<Long> = emptyList(), deleted: Boolean = false) =
        HnItemDto(id, type = "comment", by = "u$id", text = "t", kids = kids, deleted = deleted)

    @Test fun preservesOrderAndResumesAfterFailure() {
        var t = CommentTree(rootId = 1, rootKids = listOf(10, 11, 12, 13))
        assertEquals(listOf(10L, 11L), t.nextSlice(1, 2))
        t = t.applyResults(1, listOf(10L to Result.success(dto(10)), 11L to Result.failure(IOException()), 12L to Result.success(dto(12))))
        // Stops at the failure: 12 isn't shown before 11, and a retry starts at 11.
        assertEquals(listOf(10L), t.pages[1]!!.loaded)
        assertTrue(t.pages[1]!!.failed)
        assertEquals(listOf(11L, 12L), t.nextSlice(1, 2))
        val more = t.rows().last() as CommentRow.More
        assertTrue(more.failed); assertEquals(3, more.remaining)
    }

    @Test fun skipsMissingAndChildlessDeletedButKeepsDeletedParents() {
        val t = CommentTree(1, listOf(10, 11, 12)).applyResults(
            1, listOf(10L to Result.success(null), 11L to Result.success(dto(11, deleted = true)), 12L to Result.success(dto(12, kids = listOf(20), deleted = true)))
        )
        val rows = t.rows()
        assertEquals(12L, (rows[0] as CommentRow.Comment).node.id)
        assertEquals("unloaded replies offered", 12L, (rows[1] as CommentRow.More).parentId)
    }

    @Test fun collapseHidesDescendants() {
        var t = CommentTree(1, listOf(10)).applyResults(1, listOf(10L to Result.success(dto(10, kids = listOf(20, 21)))))
        t = t.applyResults(10, listOf(20L to Result.success(dto(20)), 21L to Result.success(dto(21))))
        assertEquals(3, t.rows().size)
        t = t.toggle(10)
        val rows = t.rows()
        assertEquals(1, rows.size)
        assertEquals(2, (rows[0] as CommentRow.Comment).hiddenCount)
    }
}

class ReminderTest {
    @Test fun delayUntilNextHour() {
        val now = java.time.LocalDateTime.of(2026, 1, 1, 10, 30)
        assertEquals(java.time.Duration.ofMinutes(30), dev.uthsob.hndr.core.common.Reminder.delayUntil(11, now))
        assertEquals(java.time.Duration.ofHours(23).plusMinutes(30), dev.uthsob.hndr.core.common.Reminder.delayUntil(10, now))
        assertEquals(java.time.Duration.ofDays(1), dev.uthsob.hndr.core.common.Reminder.delayUntil(10, now.withMinute(0)))
    }
}

class StreakTest {
    @Test fun streakCountsConsecutiveDays() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 3, 10)
        fun at(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val f = ::swipeStreak
        assertEquals(0, f(emptyList(), today, zone))
        assertEquals(3, f(listOf(at(today), at(today.minusDays(1)), at(today.minusDays(2)), at(today.minusDays(4))), today, zone))
        // Nothing yet today: yesterday's streak still stands.
        assertEquals(2, f(listOf(at(today.minusDays(1)), at(today.minusDays(2))), today, zone))
        assertEquals(0, f(listOf(at(today.minusDays(2))), today, zone))
    }
}
