package com.dremarc.zafiro.system

interface ScreenElementNode : ScreenTextNode {
    val className: CharSequence?
    val isClickable: Boolean
    val isEditable: Boolean
    val isScrollable: Boolean
    val boundsInScreen: ScreenRect
    override fun child(index: Int): ScreenElementNode?
}

data class ScreenElement(
    val index: Int,
    val label: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val bounds: ScreenRect,
) {
    val centerX: Int get() = bounds.centerX
    val centerY: Int get() = bounds.centerY
}

object ScreenElements {
    const val MAX_ELEMENTS = 80
    const val MAX_LABEL = 80
    const val MAX_FORMATTED_CHARS = 6000
    private const val MAX_DEPTH = 40
    private const val MAX_VISITED = 3000
    private const val LABEL_SEARCH_DEPTH = 4

    fun collect(
        root: ScreenElementNode?,
        screenWidth: Int,
        screenHeight: Int,
        maxElements: Int = MAX_ELEMENTS,
        maxLabel: Int = MAX_LABEL,
    ): List<ScreenElement> {
        if (root == null || screenWidth <= 0 || screenHeight <= 0) return emptyList()
        val screen = ScreenRect(0, 0, screenWidth, screenHeight)
        val out = ArrayList<ScreenElement>()
        var visited = 0

        fun walk(node: ScreenElementNode, depth: Int, insideActionable: Boolean) {
            if (out.size >= maxElements || depth > MAX_DEPTH || visited >= MAX_VISITED) return
            visited++
            if (!node.isVisible || node.isSensitive) return
            val clipped = clip(node.boundsInScreen, screen)
            val actionable = node.isClickable || node.isEditable
            if (clipped != null) {
                val own = ownLabel(node)
                val label = when {
                    own.isNotEmpty() -> own
                    actionable && !node.isEditable -> descendantLabel(node, LABEL_SEARCH_DEPTH)
                    else -> ""
                }
                val emit = actionable || node.isScrollable || (label.isNotEmpty() && !insideActionable)
                if (emit) {
                    out += ScreenElement(
                        index = out.size + 1,
                        label = truncate(label, maxLabel),
                        className = shortClass(node.className),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        bounds = ScreenGeometry.toRelative(clipped, screenWidth, screenHeight),
                    )
                }
            }
            for (i in 0 until node.childCount) {
                if (out.size >= maxElements) break
                val child = node.child(i) ?: continue
                try {
                    walk(child, depth + 1, insideActionable || actionable)
                } finally {
                    child.release()
                }
            }
        }
        walk(root, 0, false)
        return out
    }

    fun format(elements: List<ScreenElement>, maxChars: Int = MAX_FORMATTED_CHARS): String {
        val sb = StringBuilder()
        for (e in elements) {
            val flags = buildList {
                if (e.clickable) add("click")
                if (e.editable) add("edit")
                if (e.scrollable) add("scroll")
            }.joinToString(",")
            val line = buildString {
                append('[').append(e.index).append("] ").append(e.className)
                if (e.label.isNotEmpty()) append(" \"").append(e.label.replace('"', '\'')).append('"')
                append(" (").append(e.centerX).append(',').append(e.centerY).append(')')
                append(" [").append(e.bounds.left).append(',').append(e.bounds.top).append(',')
                    .append(e.bounds.right).append(',').append(e.bounds.bottom).append(']')
                if (flags.isNotEmpty()) append(' ').append(flags)
            }
            if (sb.length + line.length + 1 > maxChars) break
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
        }
        return sb.toString()
    }

    fun elementAt(elements: List<ScreenElement>, relX: Int, relY: Int): ScreenElement? =
        elements.filter { it.bounds.contains(relX, relY) }
            .minByOrNull { it.bounds.width.toLong() * it.bounds.height }

    private fun ownLabel(node: ScreenTextNode): String =
        (node.text?.toString()?.takeIf { it.isNotBlank() } ?: node.contentDescription?.toString())
            ?.trim()?.replace(WHITESPACE, " ").orEmpty()

    private fun descendantLabel(node: ScreenElementNode, depth: Int): String {
        if (depth <= 0) return ""
        for (i in 0 until node.childCount) {
            val child = node.child(i) ?: continue
            try {
                if (!child.isVisible || child.isSensitive) continue
                val own = ownLabel(child)
                if (own.isNotEmpty()) return own
                val deeper = descendantLabel(child, depth - 1)
                if (deeper.isNotEmpty()) return deeper
            } finally {
                child.release()
            }
        }
        return ""
    }

    private fun clip(rect: ScreenRect, screen: ScreenRect): ScreenRect? {
        val r = ScreenRect(
            maxOf(rect.left, screen.left),
            maxOf(rect.top, screen.top),
            minOf(rect.right, screen.right),
            minOf(rect.bottom, screen.bottom),
        )
        return if (r.isEmpty) null else r
    }

    private fun shortClass(name: CharSequence?): String =
        name?.toString()?.substringAfterLast('.')?.takeIf { it.isNotBlank() } ?: "View"

    private fun truncate(s: String, max: Int): String = if (s.length <= max) s else s.take(max - 1) + "…"

    private val WHITESPACE = Regex("\\s+")
}
