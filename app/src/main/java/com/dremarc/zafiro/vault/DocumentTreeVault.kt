package com.dremarc.zafiro.vault

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DocumentTreeVault(context: Context, private val treeUri: Uri) : VaultAccess {
    private val resolver = context.applicationContext.contentResolver
    private val rootId = DocumentsContract.getTreeDocumentId(treeUri)

    private data class Node(val id: String, val name: String, val mime: String, val modified: Long, val size: Long) {
        val isDirectory: Boolean get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
    }

    override suspend fun list(dir: String): List<VaultEntry> = withContext(Dispatchers.IO) {
        val base = VaultPath.normalize(dir)
        val node = resolve(VaultPath.segments(base)) ?: return@withContext emptyList()
        if (!node.isDirectory) return@withContext emptyList()
        children(node.id).map {
            VaultEntry(if (base.isEmpty()) it.name else "$base/${it.name}", it.name, it.isDirectory, it.modified, it.size)
        }
    }

    override suspend fun readText(path: String): String? = withContext(Dispatchers.IO) {
        val node = resolve(VaultPath.segments(path)) ?: return@withContext null
        if (node.isDirectory) return@withContext null
        resolver.openInputStream(documentUri(node.id))?.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    override suspend fun modifiedAt(path: String): Long? = withContext(Dispatchers.IO) {
        resolve(VaultPath.segments(path))?.takeIf { !it.isDirectory }?.modified
    }

    override suspend fun writeText(path: String, text: String) {
        withContext(Dispatchers.IO) {
            val parts = VaultPath.segments(path)
            if (parts.isEmpty()) throw VaultPathException("empty path")
            var parent = rootId
            for (segment in parts.dropLast(1)) {
                val existing = children(parent).firstOrNull { it.name == segment }
                parent = when {
                    existing == null -> create(parent, DocumentsContract.Document.MIME_TYPE_DIR, segment).id
                    existing.isDirectory -> existing.id
                    else -> throw VaultPathException("not a folder: $segment")
                }
            }
            val name = parts.last()
            val existing = children(parent).firstOrNull { it.name == name }
            val id = when {
                existing == null -> create(parent, MARKDOWN, name).id
                existing.isDirectory -> throw VaultPathException("is a folder: $name")
                else -> existing.id
            }
            val stream = resolver.openOutputStream(documentUri(id), "wt") ?: error("cannot open $name")
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    override suspend fun delete(path: String): Boolean = withContext(Dispatchers.IO) {
        val parts = VaultPath.segments(path)
        if (parts.isEmpty()) return@withContext false
        val node = resolve(parts) ?: return@withContext false
        DocumentsContract.deleteDocument(resolver, documentUri(node.id))
    }

    private fun resolve(parts: List<String>): Node? {
        var current = Node(rootId, "", DocumentsContract.Document.MIME_TYPE_DIR, 0, 0)
        for (segment in parts) {
            if (!current.isDirectory) return null
            current = children(current.id).firstOrNull { it.name == segment } ?: return null
        }
        return current
    }

    private fun children(parentId: String): List<Node> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val result = ArrayList<Node>()
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                result += Node(
                    id = cursor.getString(0),
                    name = cursor.getString(1) ?: continue,
                    mime = cursor.getString(2) ?: "",
                    modified = if (cursor.isNull(3)) 0 else cursor.getLong(3),
                    size = if (cursor.isNull(4)) 0 else cursor.getLong(4),
                )
            }
        }
        return result
    }

    private fun create(parentId: String, mime: String, name: String): Node {
        val parentUri = documentUri(parentId)
        val created = DocumentsContract.createDocument(resolver, parentUri, mime, name)
            ?: error("cannot create $name")
        val createdId = DocumentsContract.getDocumentId(created)
        val actual = children(parentId).firstOrNull { it.id == createdId }
        if (actual != null && actual.name != name && mime != DocumentsContract.Document.MIME_TYPE_DIR) {
            val renamed = DocumentsContract.renameDocument(resolver, created, name) ?: created
            return Node(DocumentsContract.getDocumentId(renamed), name, mime, 0, 0)
        }
        return Node(createdId, name, mime, 0, 0)
    }

    private fun documentUri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)

    private companion object {
        const val MARKDOWN = "text/markdown"
    }
}
