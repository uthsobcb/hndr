package dev.uthsob.hndr.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * The HN API returns one polymorphic "item" for stories, comments, jobs, polls and poll options,
 * distinguished by [type]. Every field except id is optional.
 */
@Serializable
data class HnItemDto(
    val id: Long,
    val type: String? = null,
    val by: String? = null,
    val time: Long? = null,
    val title: String? = null,
    val url: String? = null,
    val text: String? = null,
    val score: Int? = null,
    val descendants: Int? = null,
    val kids: List<Long>? = null,
    val parent: Long? = null,
    val deleted: Boolean? = null,
    val dead: Boolean? = null,
    val parts: List<Long>? = null,
    val poll: Long? = null,
)

@Serializable
data class HnUserDto(
    val id: String,
    val created: Long = 0,
    val karma: Int = 0,
    val about: String? = null,
)

interface HnApi {
    @GET("{feed}.json")
    suspend fun feed(@Path("feed") endpoint: String): List<Long>

    /** Returns JSON `null` for unknown ids, so decode with [itemOrNull]. */
    @GET("item/{id}.json")
    suspend fun item(@Path("id") id: Long): JsonElement

    @GET("user/{name}.json")
    suspend fun user(@Path("name") name: String): JsonElement
}

val hnJson = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

suspend fun HnApi.itemOrNull(id: Long): HnItemDto? =
    item(id).takeUnless { it is JsonNull }?.let { hnJson.decodeFromJsonElement<HnItemDto>(it) }

suspend fun HnApi.userOrNull(name: String): HnUserDto? =
    user(name).takeUnless { it is JsonNull }?.let { hnJson.decodeFromJsonElement<HnUserDto>(it) }
