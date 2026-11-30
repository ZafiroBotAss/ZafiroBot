package com.dremarc.grokbot.data.linux

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.util.zip.GZIPInputStream

/**
 * Extrae un tar.gz (ustar, pax y GNU longname) en [root] sin ejecutar nada.
 * Soporta ficheros, directorios, enlaces simbólicos y duros. Rechaza rutas con "..",
 * y cualquier entrada que pase por un enlace simbólico ya creado (evita escapar de la raíz).
 * Dispositivos y FIFOs se omiten.
 */
internal class TarGzExtractor(private val root: File) {

    data class Stats(
        val files: Int = 0,
        val dirs: Int = 0,
        val symlinks: Int = 0,
        val hardlinks: Int = 0,
        val skipped: Int = 0,
    )

    fun extract(archive: File, onProgress: (Float) -> Unit = {}): Stats {
        root.mkdirs()
        val total = archive.length().coerceAtLeast(1L).toFloat()
        FileInputStream(archive).use { raw ->
            var consumed = 0L
            val counting = object : FilterInputStream(raw) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = `in`.read(b, off, len)
                    if (n > 0) {
                        consumed += n
                        onProgress(consumed / total)
                    }
                    return n
                }
            }
            GZIPInputStream(BufferedInputStream(counting, BUFFER)).use { gz ->
                return readEntries(gz)
            }
        }
    }

    private fun readEntries(input: InputStream): Stats {
        var files = 0
        var dirs = 0
        var symlinks = 0
        var hardlinks = 0
        var skipped = 0
        val pending = HashMap<String, String>()
        var longName: String? = null
        var longLink: String? = null
        val header = ByteArray(BLOCK)

        while (true) {
            if (!readBlock(input, header)) break
            if (header.all { it == 0.toByte() }) break
            verifyChecksum(header)

            val type = header[TYPE_OFFSET].toInt().toChar()
            val size = parseSize(header)

            // Cabeceras que solo modifican la siguiente entrada.
            when (type) {
                'x' -> {
                    pending.putAll(parsePax(readData(input, size)))
                    skipPadding(input, size)
                    continue
                }
                'g' -> {
                    skipData(input, size)
                    continue
                }
                'L' -> {
                    longName = cleanString(readData(input, size))
                    skipPadding(input, size)
                    continue
                }
                'K' -> {
                    longLink = cleanString(readData(input, size))
                    skipPadding(input, size)
                    continue
                }
            }

            val name = pending["path"] ?: longName ?: ustarName(header)
            val linkName = pending["linkpath"] ?: longLink ?: cString(header, LINK_OFFSET, 100)
            val effectiveSize = pending["size"]?.toLongOrNull() ?: size
            val mode = parseOctal(header, MODE_OFFSET, 8).toInt()
            pending.clear()
            longName = null
            longLink = null

            val rel = normalize(name)
            when (type) {
                '0', '\u0000', '7' -> {
                    if (rel.isEmpty()) {
                        skipData(input, effectiveSize)
                        skipped++
                    } else {
                        writeFile(rel, mode, input, effectiveSize)
                        files++
                    }
                }
                '5' -> {
                    if (rel.isNotEmpty()) makeDirectory(rel)
                    dirs++
                    skipData(input, effectiveSize)
                }
                '2' -> {
                    createSymlink(rel, linkName)
                    symlinks++
                    skipData(input, effectiveSize)
                }
                '1' -> {
                    createHardLink(rel, normalize(linkName))
                    hardlinks++
                    skipData(input, effectiveSize)
                }
                else -> {
                    skipData(input, effectiveSize)
                    skipped++
                }
            }
        }
        return Stats(files, dirs, symlinks, hardlinks, skipped)
    }

    private fun writeFile(rel: String, mode: Int, input: InputStream, size: Long) {
        val target = resolveSafe(rel)
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw LinuxSetupException("El sistema base intenta sustituir un directorio por un fichero: $rel")
        }
        Files.deleteIfExists(target)
        Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            .use { out -> copyExactly(input, out, size) }
        target.toFile().setExecutable((mode and EXEC_BITS) != 0, false)
        skipPadding(input, size)
    }

    private fun makeDirectory(rel: String) {
        val target = resolveSafe(rel)
        if (Files.isSymbolicLink(target)) Files.delete(target)
        if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) Files.createDirectories(target)
    }

    private fun createSymlink(rel: String, linkName: String) {
        if (linkName.isEmpty()) throw LinuxSetupException("Enlace simbólico sin destino: $rel")
        val target = resolveSafe(rel)
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw LinuxSetupException("El sistema base intenta sustituir un directorio por un enlace: $rel")
        }
        Files.deleteIfExists(target)
        Files.createSymbolicLink(target, Paths.get(linkName))
    }

    private fun createHardLink(rel: String, sourceRel: String) {
        val source = resolveSafe(sourceRel, createParents = false)
        if (!Files.exists(source, LinkOption.NOFOLLOW_LINKS)) {
            throw LinuxSetupException("Enlace duro a un fichero que aún no existe: $sourceRel")
        }
        val target = resolveSafe(rel)
        Files.deleteIfExists(target)
        // Android (SELinux) no deja crear enlaces duros a las apps: se usa un symlink relativo.
        Files.createSymbolicLink(target, target.parent.relativize(source))
    }

    /** Devuelve la ruta bajo root. Falla si algún ancestro ya es un enlace simbólico. */
    private fun resolveSafe(rel: String, createParents: Boolean = true): Path {
        var current = root.toPath()
        val parts = rel.split('/')
        for ((index, part) in parts.withIndex()) {
            current = current.resolve(part)
            if (index < parts.lastIndex) {
                if (Files.isSymbolicLink(current)) {
                    throw LinuxSetupException("La entrada '$rel' pasa por un enlace simbólico ya creado")
                }
                if (createParents && !Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectory(current)
                }
            }
        }
        return current
    }

    private fun normalize(name: String): String {
        val parts = name.trimStart('/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) {
            throw LinuxSetupException("El sistema base contiene una ruta no permitida: $name")
        }
        return parts.joinToString("/")
    }

    private fun readBlock(input: InputStream, buffer: ByteArray): Boolean {
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n < 0) {
                if (read == 0) return false
                throw LinuxSetupException("El archivo de Ubuntu está truncado")
            }
            read += n
        }
        return true
    }

    private fun readData(input: InputStream, size: Long): ByteArray {
        if (size < 0 || size > MAX_METADATA) throw LinuxSetupException("Cabecera tar con tamaño no válido")
        val data = ByteArray(size.toInt())
        var read = 0
        while (read < data.size) {
            val n = input.read(data, read, data.size - read)
            if (n < 0) throw LinuxSetupException("El archivo de Ubuntu está truncado")
            read += n
        }
        return data
    }

    private fun skipData(input: InputStream, size: Long) {
        copyExactly(input, DISCARD, size)
        skipPadding(input, size)
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val pad = (BLOCK - size % BLOCK) % BLOCK
        if (pad > 0) copyExactly(input, DISCARD, pad)
    }

    private fun copyExactly(input: InputStream, out: OutputStream, size: Long) {
        val buffer = ByteArray(BUFFER)
        var remaining = size
        while (remaining > 0) {
            val n = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
            if (n < 0) throw LinuxSetupException("El archivo de Ubuntu está truncado")
            out.write(buffer, 0, n)
            remaining -= n
        }
    }

    private fun verifyChecksum(header: ByteArray) {
        val stored = parseOctal(header, CHECKSUM_OFFSET, 8)
        var sum = 0L
        for (i in 0 until BLOCK) {
            sum += if (i in CHECKSUM_OFFSET until CHECKSUM_OFFSET + 8) 0x20L else (header[i].toLong() and 0xff)
        }
        if (sum != stored) throw LinuxSetupException("Cabecera tar corrupta en el archivo de Ubuntu")
    }

    private fun parseSize(header: ByteArray): Long {
        if ((header[SIZE_OFFSET].toInt() and 0x80) != 0) {
            // Base-256 (GNU) para tamaños grandes.
            var value = 0L
            for (i in SIZE_OFFSET + 1 until SIZE_OFFSET + 12) {
                value = (value shl 8) or (header[i].toLong() and 0xff)
            }
            return value
        }
        return parseOctal(header, SIZE_OFFSET, 12)
    }

    private fun parseOctal(buffer: ByteArray, offset: Int, length: Int): Long {
        var value = 0L
        for (i in offset until offset + length) {
            val c = buffer[i].toInt()
            if (c == 0 || c == ' '.code) {
                if (value != 0L) break else continue
            }
            if (c < '0'.code || c > '7'.code) {
                throw LinuxSetupException("Cabecera tar con número no válido")
            }
            value = value * 8 + (c - '0'.code)
        }
        return value
    }

    private fun cString(buffer: ByteArray, offset: Int, length: Int): String {
        var end = offset
        while (end < offset + length && buffer[end] != 0.toByte()) end++
        return String(buffer, offset, end - offset, StandardCharsets.UTF_8)
    }

    private fun cleanString(data: ByteArray): String {
        val end = data.indexOf(0.toByte()).let { if (it < 0) data.size else it }
        return String(data, 0, end, StandardCharsets.UTF_8)
    }

    private fun ustarName(header: ByteArray): String {
        val name = cString(header, NAME_OFFSET, 100)
        val magic = cString(header, MAGIC_OFFSET, 6)
        if (!magic.startsWith("ustar")) return name
        val prefix = cString(header, PREFIX_OFFSET, 155)
        return if (prefix.isEmpty()) name else "$prefix/$name"
    }

    /** Registros pax: "<longitud> <clave>=<valor>\n". */
    private fun parsePax(data: ByteArray): Map<String, String> {
        val out = HashMap<String, String>()
        var pos = 0
        while (pos < data.size) {
            var space = pos
            while (space < data.size && data[space] != ' '.code.toByte()) space++
            val length = String(data, pos, space - pos, StandardCharsets.UTF_8).toIntOrNull()
                ?: throw LinuxSetupException("Cabecera pax corrupta en el archivo de Ubuntu")
            if (length <= 0 || pos + length > data.size) {
                throw LinuxSetupException("Cabecera pax corrupta en el archivo de Ubuntu")
            }
            val record = String(data, space + 1, pos + length - space - 2, StandardCharsets.UTF_8)
            val eq = record.indexOf('=')
            if (eq > 0) out[record.substring(0, eq)] = record.substring(eq + 1)
            pos += length
        }
        return out
    }

    companion object {
        // OutputStream.nullOutputStream() exige API 33; minSdk es 26.
        private val DISCARD = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
        private const val BLOCK = 512
        private const val BUFFER = 64 * 1024
        private const val MAX_METADATA = 1L shl 20
        private const val NAME_OFFSET = 0
        private const val MODE_OFFSET = 100
        private const val SIZE_OFFSET = 124
        private const val CHECKSUM_OFFSET = 148
        private const val TYPE_OFFSET = 156
        private const val LINK_OFFSET = 157
        private const val MAGIC_OFFSET = 257
        private const val PREFIX_OFFSET = 345
        private const val EXEC_BITS = 0b001_001_001
    }
}
