package dev.uthsob.hndr.core.common

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Safelist

sealed interface HtmlBlock {
    data class Paragraph(val text: AnnotatedString) : HtmlBlock
    data class Heading(val text: AnnotatedString) : HtmlBlock
    data class Quote(val text: AnnotatedString) : HtmlBlock
    data class Code(val code: String) : HtmlBlock
    data class ListItem(val marker: String, val text: AnnotatedString) : HtmlBlock
}

/**
 * Turns untrusted HTML (HN text, extracted articles) into native text blocks.
 * Input is first cleaned to a tag whitelist; only http(s) links become clickable; nothing is executed.
 * HN marks quotes with a leading ">" rather than <blockquote>; both are supported.
 */
class HtmlBlockParser(
    private val linkStyles: TextLinkStyles?,
    private val codeStyle: SpanStyle = SpanStyle(fontFamily = FontFamily.Monospace),
    private val onLink: (String) -> Unit = {},
) {
    private val safelist = Safelist.basic().addTags("h1", "h2", "h3", "h4", "h5", "h6", "pre", "code")

    fun parse(html: String?): List<HtmlBlock> {
        if (html.isNullOrBlank()) return emptyList()
        val body = Jsoup.parseBodyFragment(Jsoup.clean(html, "https://news.ycombinator.com/", safelist, outputSettings)).body()
        val out = mutableListOf<HtmlBlock>()
        val pending = mutableListOf<Node>()
        fun flush() {
            if (pending.isEmpty()) return
            paragraph(pending.toList())?.let(out::add)
            pending.clear()
        }
        fun block(e: Element) {
            when (e.tagName()) {
                "p", "div" -> {
                    if (e.children().any { it.tagName() in BLOCK_TAGS }) {
                        e.childNodes().forEach { visit(it, pending, ::flush, ::block) }
                    } else {
                        paragraph(e.childNodes())?.let(out::add)
                    }
                }
                "pre" -> out += HtmlBlock.Code(e.wholeText().trimEnd('\n'))
                "blockquote" -> inline(e.childNodes()).takeIf { it.isNotBlank() }?.let { out += HtmlBlock.Quote(it) }
                "h1", "h2", "h3", "h4", "h5", "h6" -> inline(e.childNodes()).takeIf { it.isNotBlank() }?.let { out += HtmlBlock.Heading(it) }
                "ul", "ol" -> e.children().filter { it.tagName() == "li" }.forEachIndexed { i, li ->
                    out += HtmlBlock.ListItem(if (e.tagName() == "ol") "${i + 1}." else "•", inline(li.childNodes()))
                }
                else -> pending += e
            }
        }
        body.childNodes().forEach { visit(it, pending, ::flush, ::block) }
        flush()
        return out
    }

    private fun visit(node: Node, pending: MutableList<Node>, flush: () -> Unit, block: (Element) -> Unit) {
        if (node is Element && node.tagName() in BLOCK_TAGS) {
            flush(); block(node)
        } else {
            pending += node
        }
    }

    private fun paragraph(nodes: List<Node>): HtmlBlock? {
        val text = inline(nodes)
        val trimmed = text.text.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith(">")) {
            val start = text.text.indexOf('>') + 1
            HtmlBlock.Quote(text.subSequence(start, text.length).trimStart())
        } else {
            HtmlBlock.Paragraph(text.trimStart())
        }
    }

    private fun inline(nodes: List<Node>): AnnotatedString = buildAnnotatedString {
        fun walk(n: Node) {
            when (n) {
                is TextNode -> append(n.text().replace(Regex("\\s+"), " "))
                is Element -> when (n.tagName()) {
                    "br" -> append('\n')
                    "i", "em" -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { n.childNodes().forEach(::walk) }
                    "b", "strong" -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { n.childNodes().forEach(::walk) }
                    "code" -> withStyle(codeStyle) { append(n.wholeText()) }
                    "a" -> {
                        val href = n.attr("abs:href").ifBlank { n.attr("href") }
                        if (isWebUrl(href)) {
                            withLink(LinkAnnotation.Url(href, linkStyles) { onLink(href) }) { n.childNodes().forEach(::walk) }
                        } else {
                            n.childNodes().forEach(::walk)
                        }
                    }
                    else -> n.childNodes().forEach(::walk)
                }
            }
        }
        nodes.forEach(::walk)
    }

    private fun AnnotatedString.trimStart(): AnnotatedString {
        val i = text.indexOfFirst { !it.isWhitespace() }
        return if (i <= 0) this else subSequence(i, length)
    }

    private fun AnnotatedString.isNotBlank() = text.isNotBlank()

    companion object {
        private val BLOCK_TAGS = setOf("p", "div", "pre", "blockquote", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6")
        private val outputSettings = org.jsoup.nodes.Document.OutputSettings().prettyPrint(false)

        /** Plain text, for previews, share text and word counts. */
        fun plainText(html: String?): String =
            if (html.isNullOrBlank()) "" else Jsoup.parseBodyFragment(html.replace("<p>", "\n\n")).wholeText().trim()
    }
}
