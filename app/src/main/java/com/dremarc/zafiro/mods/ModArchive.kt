package com.dremarc.zafiro.mods

import com.dremarc.zafiro.i18n.tr
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

class ModInstallException(message: String) : Exception(message)

class ModPackage(
    val manifest: ModManifest,
    val manifestBytes: ByteArray,
    val signature: ByteArray?,
    val files: Map<String, ByteArray>,
)

object ModArchive {
    const val MAX_ZIP_BYTES = 2 * 1024 * 1024
    const val MAX_ENTRIES = 200
    const val MAX_ENTRY_BYTES = 1024 * 1024
    const val MAX_TOTAL_BYTES = 4 * 1024 * 1024
    const val MAX_MANIFEST_BYTES = 64 * 1024
    const val SIGNATURE_FILE = "mod.sig"

    private val ALLOWED_EXTENSIONS = setOf("json", "md", "txt", "png", "webp", "sig")
    private val ALLOWED_PLAIN = setOf("LICENSE", "NOTICE", "COPYING")

    fun safeEntryName(name: String): String? {
        if (name.isEmpty() || name.length > 200) return null
        if ('\\' in name || ':' in name || name.any { it.code < 0x20 }) return null
        if (name.startsWith("/")) return null
        val parts = name.trimEnd('/').split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return null
        return name
    }

    private fun allowedFile(name: String): Boolean {
        val base = name.substringAfterLast('/')
        if (base in ALLOWED_PLAIN) return true
        val ext = base.substringAfterLast('.', "").lowercase()
        return ext in ALLOWED_EXTENSIONS
    }

    fun read(bytes: ByteArray, appVersion: String = ""): Result<ModPackage> = runCatching {
        if (bytes.size > MAX_ZIP_BYTES) throw ModInstallException(tr("El archivo supera el máximo de 2 MB."))
        val files = LinkedHashMap<String, ByteArray>()
        var entries = 0
        var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) throw ModInstallException(tr("El archivo tiene más de {0} entradas.", MAX_ENTRIES))
                    val name = safeEntryName(entry.name)
                        ?: throw ModInstallException(tr("Ruta no permitida dentro del archivo: {0}", entry.name.take(80)))
                    if (entry.isDirectory) continue
                    if (!allowedFile(name)) throw ModInstallException(tr("Tipo de archivo no permitido en un mod: {0}", name.take(80)))
                    if (name in files) throw ModInstallException(tr("Archivo repetido: {0}", name.take(80)))
                    val data = readCapped(zip, MAX_ENTRY_BYTES)
                        ?: throw ModInstallException(tr("Un archivo del mod es demasiado grande: {0}", name.take(80)))
                    total += data.size
                    if (total > MAX_TOTAL_BYTES) throw ModInstallException(tr("El mod descomprimido es demasiado grande."))
                    files[name] = data
                }
            }
        } catch (e: ZipException) {
            throw ModInstallException(tr("No es un archivo .zmod válido."))
        }
        if (entries == 0) throw ModInstallException(tr("No es un archivo .zmod válido."))
        val manifestBytes = files[ModManifest.FILE_NAME] ?: throw ModInstallException(tr("Falta mod.json en la raíz del archivo."))
        if (manifestBytes.size > MAX_MANIFEST_BYTES) throw ModInstallException(tr("mod.json es demasiado grande."))
        val manifest = ModManifest.parse(manifestBytes.decodeToString()).getOrElse {
            throw ModInstallException(tr("mod.json no es válido: {0}", it.message.orEmpty().take(160)))
        }
        val errors = ModValidator.validate(manifest, appVersion)
        if (errors.isNotEmpty()) throw ModInstallException(errors.joinToString("\n"))
        ModPackage(manifest, manifestBytes, files[SIGNATURE_FILE], files)
    }

    fun extract(pkg: ModPackage, root: File): File {
        val dest = File(File(root, pkg.manifest.id), pkg.manifest.version)
        if (dest.exists()) dest.deleteRecursively()
        if (!dest.mkdirs()) throw ModInstallException(tr("No se pudo guardar el mod."))
        val base = dest.canonicalPath + File.separator
        for ((name, data) in pkg.files) {
            val out = File(dest, name).canonicalFile
            if (!out.path.startsWith(base)) {
                dest.deleteRecursively()
                throw ModInstallException(tr("Ruta no permitida dentro del archivo: {0}", name.take(80)))
            }
            out.parentFile?.mkdirs()
            out.writeBytes(data)
        }
        return dest
    }

    private fun readCapped(zip: ZipInputStream, cap: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            if (out.size() + read > cap) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
