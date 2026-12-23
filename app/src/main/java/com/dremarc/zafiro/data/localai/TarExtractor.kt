package com.dremarc.zafiro.data.localai

import java.io.File
import java.io.IOException
import java.io.InputStream

object TarExtractor {
    private const val BLOCK = 512
    private const val MAX_FILE = 200L * 1024 * 1024

    fun extract(input: InputStream, prefix: String, wanted: Set<String>, dest: File): Set<String> {
        val found = mutableSetOf<String>()
        val header = ByteArray(BLOCK)
        val buffer = ByteArray(64 * 1024)
        dest.mkdirs()
        while (readFully(input, header)) {
            if (header.all { it == 0.toByte() }) break
            val name = text(header, 0, 100)
            val folder = text(header, 345, 155)
            val path = if (folder.isEmpty()) name else "$folder/$name"
            val size = text(header, 124, 12).trim().ifEmpty { "0" }.toLongOrNull(8)
                ?: throw IOException("tar")
            val type = header[156].toInt().toChar()
            val target = path.removePrefix(prefix)
            val take = (type == '0' || type == '\u0000') && path.startsWith(prefix) && target in wanted &&
                '/' !in target && '\\' !in target && target != ".." && size in 0..MAX_FILE
            var left = size
            val output = if (take) File(dest, target).outputStream() else null
            output.use {
                while (left > 0) {
                    val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    if (read < 0) throw IOException("tar")
                    it?.write(buffer, 0, read)
                    left -= read
                }
            }
            var padding = ((BLOCK - size % BLOCK) % BLOCK).toInt()
            while (padding > 0) {
                val read = input.read(buffer, 0, padding)
                if (read < 0) throw IOException("tar")
                padding -= read
            }
            if (take) found += target
        }
        return found
    }

    private fun readFully(input: InputStream, block: ByteArray): Boolean {
        var done = 0
        while (done < block.size) {
            val read = input.read(block, done, block.size - done)
            if (read < 0) {
                if (done == 0) return false
                throw IOException("tar")
            }
            done += read
        }
        return true
    }

    private fun text(block: ByteArray, from: Int, length: Int): String {
        var end = from
        while (end < from + length && block[end] != 0.toByte()) end++
        return String(block, from, end - from, Charsets.UTF_8)
    }
}
