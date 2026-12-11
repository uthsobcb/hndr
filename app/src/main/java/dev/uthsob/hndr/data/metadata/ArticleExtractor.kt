package dev.uthsob.hndr.data.metadata

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.safety.Safelist

data class ExtractedArticle(val title: String?, val html: String, val wordCount: Int)

/**
 * Small readability-style heuristic: pick the element whose direct paragraphs hold the most text.
 * Output is sanitized to text-level HTML (no scripts, styles, images, iframes or event handlers);
 * it is rendered natively, never in a WebView. Returns null when the page doesn't look like an article
 * (too little text), which includes paywalled pages: we never try to get around them.
 */
object ArticleExtractor {
    private val safelist = Safelist.basic()
        .addTags("h1", "h2", "h3", "h4", "h5", "h6", "pre", "code")
        .removeTags("img")

    fun extract(html: String, baseUrl: String): ExtractedArticle? {
        val doc = Jsoup.parse(html, baseUrl)
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() } ?: doc.title().ifBlank { null }
        doc.select("script, style, noscript, iframe, form, nav, header, footer, aside, svg, button, input, figure, [aria-hidden=true]").remove()
        val candidate = doc.selectFirst("article")?.takeIf { textLength(it) > 500 }
            ?: doc.select("main, section, div").maxByOrNull(::textLength)
            ?: return null
        val clean = Jsoup.clean(candidate.html(), baseUrl, safelist)
        val words = Jsoup.parse(clean).text().split(Regex("\\s+")).count { it.isNotBlank() }
        if (words < 200) return null
        return ExtractedArticle(title, clean, words)
    }

    private fun textLength(e: Element): Int = e.children().filter { it.tagName() == "p" }.sumOf { it.text().length }
}
