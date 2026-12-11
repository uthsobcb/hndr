package dev.uthsob.hndr

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.uthsob.hndr.core.database.HackerDeckDatabase
import dev.uthsob.hndr.data.remote.HnApi
import dev.uthsob.hndr.data.remote.HnItemDto
import dev.uthsob.hndr.data.remote.hnJson
import dev.uthsob.hndr.data.repository.LibraryRepository
import dev.uthsob.hndr.data.repository.SettingsRepository
import dev.uthsob.hndr.data.repository.StoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.encodeToJsonElement
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

/** Deterministic in-memory Hacker News. Set [offline] to make every call throw. */
class FakeHnApi : HnApi {
    val feeds = mutableMapOf<String, List<Long>>()
    val items = mutableMapOf<Long, HnItemDto>()
    var offline = false
    var itemRequests = 0

    fun story(id: Long, title: String = "Story $id", url: String? = "https://example.com/$id", kids: List<Long> = emptyList(), score: Int = id.toInt()) =
        HnItemDto(id = id, type = "story", by = "author$id", time = 1_700_000_000 + id, title = title, url = url, score = score, descendants = kids.size, kids = kids)
            .also { items[id] = it }

    fun comment(id: Long, parent: Long, kids: List<Long> = emptyList(), deleted: Boolean = false) =
        HnItemDto(id = id, type = "comment", by = if (deleted) null else "c$id", time = 1_700_000_000, text = if (deleted) null else "<p>Comment $id", parent = parent, kids = kids, deleted = deleted)
            .also { items[id] = it }

    override suspend fun feed(endpoint: String): List<Long> {
        if (offline) throw IOException("offline")
        return feeds[endpoint].orEmpty()
    }

    override suspend fun item(id: Long): JsonElement {
        if (offline) throw IOException("offline")
        itemRequests++
        return items[id]?.let { hnJson.encodeToJsonElement(it) } ?: JsonNull
    }

    override suspend fun user(name: String): JsonElement = JsonNull
}

class TestGraph {
    val context: Context = ApplicationProvider.getApplicationContext()
    val api = FakeHnApi()
    val db: HackerDeckDatabase = Room.inMemoryDatabaseBuilder(context, HackerDeckDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val stories = StoryRepository(api, db, OkHttpClient())
    val library = LibraryRepository(db)
    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) {
            File.createTempFile("settings", ".preferences_pb", context.cacheDir).also { it.delete() }
        }
    )

    fun close() = db.close()
}
