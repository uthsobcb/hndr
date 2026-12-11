package dev.uthsob.hndr.feature.comments

import dev.uthsob.hndr.data.remote.HnItemDto

data class CommentNode(
    val id: Long,
    val author: String?,
    val time: Long,
    val html: String?,
    val kids: List<Long>,
    val deleted: Boolean,
    val dead: Boolean,
)

/** Children of one parent (the story or a comment) loaded so far, in HN order. */
data class ChildPage(val loaded: List<Long> = emptyList(), val cursor: Int = 0, val loading: Boolean = false, val failed: Boolean = false)

sealed interface CommentRow {
    val key: String
    /** [hiddenCount]: loaded replies hidden by collapsing. */
    data class Comment(val node: CommentNode, val depth: Int, val collapsed: Boolean, val hiddenCount: Int) : CommentRow {
        override val key get() = "c${node.id}"
    }
    /** "Show N replies" / "Load more comments" / retry, for [parentId]'s unloaded kids. */
    data class More(val parentId: Long, val depth: Int, val remaining: Int, val loading: Boolean, val failed: Boolean, val isRoot: Boolean) : CommentRow {
        override val key get() = "m$parentId"
    }
}

/**
 * Immutable comment thread state. Nothing is fetched recursively: each parent loads its kids one
 * page at a time on request, so a 2,000-comment thread costs a few dozen requests until explored.
 */
data class CommentTree(
    val rootId: Long,
    val rootKids: List<Long>,
    val nodes: Map<Long, CommentNode> = emptyMap(),
    val pages: Map<Long, ChildPage> = emptyMap(),
    val collapsed: Set<Long> = emptySet(),
) {
    fun kidsOf(parentId: Long): List<Long> = if (parentId == rootId) rootKids else nodes[parentId]?.kids.orEmpty()

    fun nextSlice(parentId: Long, pageSize: Int): List<Long> {
        val page = pages[parentId] ?: ChildPage()
        val kids = kidsOf(parentId)
        return kids.subList(page.cursor.coerceAtMost(kids.size), minOf(page.cursor + pageSize, kids.size))
    }

    fun markLoading(parentId: Long) = copy(pages = pages + (parentId to (pages[parentId] ?: ChildPage()).copy(loading = true, failed = false)))

    /**
     * Applies fetched items in order. Stops at the first network failure so order is preserved
     * and a retry resumes exactly there. Missing items and childless deleted/dead comments are skipped.
     */
    fun applyResults(parentId: Long, results: List<Pair<Long, Result<HnItemDto?>>>): CommentTree {
        val page = pages[parentId] ?: ChildPage()
        val newNodes = nodes.toMutableMap()
        val loaded = page.loaded.toMutableList()
        var consumed = 0
        var failed = false
        for ((id, result) in results) {
            if (result.isFailure) { failed = true; break }
            consumed++
            val dto = result.getOrNull() ?: continue
            val node = CommentNode(dto.id, dto.by, dto.time ?: 0, dto.text, dto.kids.orEmpty(), dto.deleted == true, dto.dead == true)
            if ((node.deleted || node.dead) && node.kids.isEmpty()) continue
            if (id !in loaded) { newNodes[id] = node; loaded += id }
        }
        return copy(nodes = newNodes, pages = pages + (parentId to ChildPage(loaded, page.cursor + consumed, loading = false, failed = failed)))
    }

    fun toggle(id: Long) = copy(collapsed = if (id in collapsed) collapsed - id else collapsed + id)

    fun rows(): List<CommentRow> {
        val out = ArrayList<CommentRow>()
        fun walk(parentId: Long, depth: Int) {
            val page = pages[parentId] ?: ChildPage()
            for (id in page.loaded) {
                val node = nodes[id] ?: continue
                val isCollapsed = id in collapsed
                out += CommentRow.Comment(node, depth, isCollapsed, if (isCollapsed) countLoaded(id) else 0)
                if (!isCollapsed) walk(id, depth + 1)
            }
            val total = kidsOf(parentId).size
            if (page.cursor < total) {
                out += CommentRow.More(parentId, depth, total - page.cursor, page.loading, page.failed, parentId == rootId)
            }
        }
        walk(rootId, 0)
        return out
    }

    private fun countLoaded(id: Long): Int = pages[id]?.loaded?.sumOf { 1 + countLoaded(it) } ?: 0
}
