package dev.uthsob.hndr.data.metadata

import dev.uthsob.hndr.core.common.isWebUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.safety.Safelist
import java.net.URI

data class ParsedMetadata(val description: String?, val imageUrl: String?, val faviconUrl: String?)

object MetadataParser {
    fun parse(html: String, baseUrl: String): ParsedMetadata {
        val doc = Jsoup.parse(html, baseUrl)
        fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
            doc.selectFirst("meta[property=$key], meta[name=$key]")?.attr("content")?.takeIf { it.isNotBlank() }
        }
        fun abs(raw: String?): String? = raw?.let { runCatching { URI(baseUrl).resolve(it.trim()).toString() }.getOrNull() }?.takeIf(::isWebUrl)

        val description = meta("og:description", "twitter:description", "description")
            ?.let { Jsoup.clean(it, Safelist.none()) }
            ?.let { org.jsoup.parser.Parser.unescapeEntities(it, false) }
            ?.replace(Regex("\\s+"), " ")?.trim()
            ?.takeIf { it.length >= 20 }
            ?.let { if (it.length > 280) it.take(277).trimEnd() + "…" else it }
        val image = abs(meta("og:image", "og:image:url", "og:image:secure_url", "twitter:image", "twitter:image:src"))
        val favicon = favicon(doc, ::abs)
        return ParsedMetadata(description, image, favicon)
    }

    private fun favicon(doc: Document, abs: (String?) -> String?): String? {
        val links = doc.select("link[rel][href]")
        val pick = links.firstOrNull { it.attr("rel").contains("apple-touch-icon", true) }
            ?: links.firstOrNull { it.attr("rel").split(' ').any { r -> r.equals("icon", true) } }
            ?: links.firstOrNull { it.attr("rel").contains("icon", true) }
        return abs(pick?.attr("href")) ?: abs("/favicon.ico")
    }
}
