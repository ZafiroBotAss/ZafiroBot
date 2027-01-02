package com.dremarc.zafiro.vault

import com.dremarc.zafiro.memory.TextNormalizer

/** Tags (normalised) and wikilink targets (normalised titles) found in one note. */
data class NoteLinks(val path: String, val tags: List<String>, val targets: List<String>)

data class NoteInfo(val path: String, val title: String, val folder: String, val modifiedAt: Long)

internal fun IndexedNote.info() = NoteInfo(path, NoteText.title(path), VaultPath.parent(path), modifiedAt)

/** Which vault paths Zafiro reads: skips dot-folders, its own export folder and user exclusions. */
object NoteScope {
    private fun key(path: String): List<String> = VaultPath.segments(path).map(TextNormalizer::normalize)

    fun allowed(path: String, excluded: List<String>): Boolean {
        val raw = VaultPath.segments(path)
        if (raw.any { it.startsWith(".") } || raw.firstOrNull() == VaultLayout.OWNED) return false
        val segments = raw.map(TextNormalizer::normalize)
        val joined = segments.joinToString("/")
        return excluded.none { entry ->
            val ex = runCatching { key(entry).joinToString("/") }.getOrDefault("")
            ex.isNotEmpty() && (joined == ex || joined.startsWith("$ex/") || ('/' !in ex && ex in segments))
        }
    }
}

object NoteGraphParser {
    private const val MAX_TAGS = 30
    private const val MAX_LINKS = 200
    private val fence = Regex("(?s)(```|~~~).*?(\\1|\\z)")
    private val frontmatter = Regex("(?s)\\A---\\r?\\n(.*?)\\r?\\n---")
    private val wikilink = Regex("\\[\\[([^\\]|#\\n]+)(?:#[^\\]|\\n]*)?(?:\\|[^\\]\\n]*)?]]")
    private val inlineTag = Regex("(?:^|[\\s(])#(\\p{L}[\\p{L}\\p{N}_/-]*)", RegexOption.MULTILINE)
    private val tagsLine = Regex("(?im)^tags?\\s*:[ \\t]*(.*)$")
    private val listItem = Regex("^\\s*-\\s+(.+)$")
    private val hub = TextNormalizer.normalize("Neurona central")

    fun parse(path: String, text: String): NoteLinks {
        val head = frontmatter.find(text)
        val body = fence.replace(text.substring(head?.range?.last?.plus(1) ?: 0), " ")
        val tags = LinkedHashSet<String>()
        head?.let { frontmatterTags(it.groupValues[1]).forEach { tag -> tags += tag } }
        inlineTag.findAll(body).forEach { tags += normalizeTag(it.groupValues[1]) }
        val targets = LinkedHashSet<String>()
        for (match in wikilink.findAll(body)) {
            val name = match.groupValues[1].trim().substringAfterLast('/').removeSuffix(".md")
            val target = TextNormalizer.normalize(name)
            if (target.isNotEmpty() && target != hub && target != TextNormalizer.normalize(NoteText.title(path))) targets += target
            if (targets.size >= MAX_LINKS) break
        }
        return NoteLinks(path, tags.filter { it.isNotEmpty() }.take(MAX_TAGS), targets.toList())
    }

    private fun normalizeTag(raw: String) = TextNormalizer.normalize(raw.trim().trim('#'))

    private fun frontmatterTags(yaml: String): List<String> {
        val lines = yaml.lines()
        val out = ArrayList<String>()
        for ((i, line) in lines.withIndex()) {
            val value = tagsLine.find(line)?.groupValues?.get(1)?.trim() ?: continue
            if (value.isEmpty()) {
                lines.drop(i + 1).takeWhile { listItem.matches(it) }.forEach { out += listItem.find(it)!!.groupValues[1] }
            } else {
                out += value.trim('[', ']').split(',', ' ').filter { it.isNotBlank() }
            }
            break
        }
        return out.map { normalizeTag(it.trim('"', '\'')) }
    }
}

object NoteTitles {
    private val filler = Regex("^(?:la |el |mi )?notas? (?:de |del |sobre |about |on )?")

    /** Notes whose whole title is named in the query ("nota de PatitasVet"), most specific first. */
    fun hits(query: String, notes: List<IndexedNote>): List<IndexedNote> {
        val words = TextNormalizer.tokens(query).toSet()
        if (words.isEmpty()) return emptyList()
        return notes.mapNotNull { note ->
            val title = TextNormalizer.tokens(NoteText.title(note.path))
            if (title.isNotEmpty() && words.containsAll(title)) note to title.size else null
        }.sortedWith(compareByDescending<Pair<IndexedNote, Int>> { it.second }.thenByDescending { it.first.modifiedAt })
            .map { it.first }
    }

    /** Exact (3) > prefix (2) > contains (1) on normalised titles; 0 = no match. */
    fun score(name: String, path: String): Int {
        val wanted = TextNormalizer.normalize(name).replace(filler, "").trim()
        val title = TextNormalizer.normalize(NoteText.title(path))
        return when {
            wanted.isEmpty() -> 0
            title == wanted -> 3
            title.startsWith(wanted) -> 2
            wanted in title -> 1
            TextNormalizer.tokens(wanted).let { it.isNotEmpty() && TextNormalizer.tokenSet(title).containsAll(it) } -> 1
            else -> 0
        }
    }
}

data class GraphNode(val id: String, val label: String, val isTag: Boolean)

data class GraphEdge(val from: String, val to: String, val kind: String)

/** Pure snapshot of the note graph for a future graph view: at most [NoteGraph.MAX_SNAPSHOT_NODES] nodes. */
data class NoteGraphSnapshot(val nodes: List<GraphNode>, val edges: List<GraphEdge>)

class NoteGraph(private val notes: List<IndexedNote>, links: List<NoteLinks>) {
    private val linksByPath = links.associateBy { it.path }
    private val byTitle: Map<String, List<String>> =
        notes.groupBy({ TextNormalizer.normalize(NoteText.title(it.path)) }, { it.path })
    private val modified = notes.associate { it.path to it.modifiedAt }
    private val incoming: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        for (n in notes) outgoing(n.path).forEach { getOrPut(it) { ArrayList() } += n.path }
    }
    private val byTag: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        for (n in notes) linksByPath[n.path]?.tags?.forEach { getOrPut(it) { ArrayList() } += n.path }
    }

    fun outgoing(path: String): List<String> =
        linksByPath[path]?.targets.orEmpty().flatMap { byTitle[it].orEmpty() }.filter { it != path }.distinct()

    fun linked(path: String): List<String> = (outgoing(path) + incoming[path].orEmpty()).distinct()

    fun sharingTags(path: String): List<String> = linksByPath[path]?.tags.orEmpty()
        .flatMap { tag -> byTag[tag].orEmpty().takeIf { it.size <= MAX_TAG_GROUP }.orEmpty() }
        .filter { it != path }.distinct()

    fun sameFolder(path: String): List<String> {
        val folder = VaultPath.parent(path)
        return notes.filter { it.path != path && VaultPath.parent(it.path) == folder }.map { it.path }
    }

    /** Neighbours ranked wikilink (3) > shared tag (2) > same folder (1), newest first within a tier. */
    fun neighbours(path: String, limit: Int): List<String> {
        val weight = HashMap<String, Int>()
        sameFolder(path).forEach { weight[it] = 1 }
        sharingTags(path).forEach { weight[it] = 2 }
        linked(path).forEach { weight[it] = 3 }
        return weight.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { modified[it.key] ?: 0L }.thenBy { it.key })
            .take(limit).map { it.key }
    }

    fun snapshot(maxNodes: Int = MAX_SNAPSHOT_NODES): NoteGraphSnapshot {
        val degree = notes.associate { it.path to linked(it.path).size + (linksByPath[it.path]?.tags?.size ?: 0) }
        val chosen = notes.sortedByDescending { degree[it.path] }.take(maxNodes - maxNodes / 5).map { it.path }.toSet()
        val nodes = ArrayList<GraphNode>(chosen.map { GraphNode(it, NoteText.title(it), false) })
        val edges = ArrayList<GraphEdge>()
        for (path in chosen) {
            outgoing(path).filter { it in chosen }.forEach { edges += GraphEdge(path, it, "link") }
            for (tag in linksByPath[path]?.tags.orEmpty()) {
                if (nodes.none { it.id == "#$tag" } && nodes.size < maxNodes) nodes += GraphNode("#$tag", "#$tag", true)
                if (nodes.any { it.id == "#$tag" }) edges += GraphEdge(path, "#$tag", "tag")
            }
        }
        return NoteGraphSnapshot(nodes, edges)
    }

    companion object {
        const val MAX_SNAPSHOT_NODES = 150
        private const val MAX_TAG_GROUP = 20
    }
}
