package com.dremarc.zafiro.data.media

import java.io.File
import java.security.MessageDigest

/**
 * Miniaturas de las fotos adjuntas. Viven solo en el teléfono: filesDir/thumbs/<clave>.jpg.
 * La clave es un hash del contenido (determinista), así que se guarda en el JSON de adjuntos
 * sin tocar el esquema de Room y la miniatura del cuadro previo coincide con la del mensaje enviado.
 */
object ThumbLogic {
    const val MAX_SIDE = 256
    const val JPEG_QUALITY = 70
    const val KEY_LENGTH = 32

    /** Clave estable (32 hex) a partir del base64 del adjunto. */
    fun keyFor(base64: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(base64.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02x".format(it) }.take(KEY_LENGTH)
    }

    /** Solo claves que generamos nosotros: evita rutas raras si el JSON guardado se altera. */
    fun isValidKey(key: String?): Boolean =
        key != null && key.length == KEY_LENGTH && key.all { it in '0'..'9' || it in 'a'..'f' }

    fun fileName(key: String): String = "$key.jpg"

    fun keyOfFileName(name: String): String? =
        name.removeSuffix(".jpg").takeIf { name.endsWith(".jpg") && isValidKey(it) }

    /** Tamaño final (ancho, alto) con el lado largo a [max] como mucho; nunca agranda. */
    fun targetSize(width: Int, height: Int, max: Int = MAX_SIDE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val longest = maxOf(width, height)
        if (longest <= max) return width to height
        return (width.toLong() * max / longest).toInt().coerceAtLeast(1) to
            (height.toLong() * max / longest).toInt().coerceAtLeast(1)
    }

    /** Mayor potencia de 2 que deja el lado largo decodificado >= [target]. */
    fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        val longest = maxOf(width, height)
        while (target > 0 && longest / (sample * 2) >= target) sample *= 2
        return sample
    }

    enum class Show { THUMBNAIL, ICON_CARD }

    /** Miniatura solo para imágenes con clave válida y fichero presente; si no, tarjeta con icono. */
    fun decide(isImage: Boolean, key: String?, fileExists: Boolean): Show =
        if (isImage && isValidKey(key) && fileExists) Show.THUMBNAIL else Show.ICON_CARD

    class Entry(val name: String, val lastModified: Long)

    /**
     * Nombres de fichero huérfanos: no referenciados por ningún mensaje y más viejos que [graceMs]
     * (las miniaturas del cuadro previo aún sin enviar son recientes y se respetan).
     */
    fun orphans(entries: List<Entry>, referenced: Set<String>, nowMs: Long, graceMs: Long = GRACE_MS): List<String> =
        entries.filter { e ->
            val key = keyOfFileName(e.name)
            // Los .tmp y nombres ajenos también se limpian si son viejos.
            (key == null || key !in referenced) && nowMs - e.lastModified >= graceMs
        }.map { it.name }

    const val GRACE_MS = 24L * 60 * 60 * 1000
}

/** Genera los bytes JPEG de la miniatura; la implementación Android usa Bitmap. */
fun interface ThumbCodec {
    fun encode(base64Jpeg: String): ByteArray?
}

class ThumbnailStore(private val dir: File, private val codec: ThumbCodec) {

    fun fileFor(key: String): File? = ThumbLogic.isValidKey(key).takeIf { it }?.let { File(dir, ThumbLogic.fileName(key)) }

    fun exists(key: String?): Boolean = key != null && fileFor(key)?.isFile == true

    /** Crea la miniatura si no existe (idempotente). Devuelve el fichero o null si falla. */
    fun ensure(key: String, base64Jpeg: String): File? {
        val target = fileFor(key) ?: return null
        if (target.isFile && target.length() > 0) return target
        return try {
            val bytes = codec.encode(base64Jpeg) ?: return null
            dir.mkdirs()
            val tmp = File(dir, "$key.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return null
            }
            target
        } catch (e: Exception) {
            null
        }
    }

    /** Borra las miniaturas que ningún mensaje referencia. Devuelve cuántas borró. */
    fun sweep(referencedKeys: Set<String>, nowMs: Long = System.currentTimeMillis()): Int {
        val files = dir.listFiles().orEmpty().filter { it.isFile }
        val names = ThumbLogic.orphans(files.map { ThumbLogic.Entry(it.name, it.lastModified()) }, referencedKeys, nowMs)
        return files.count { it.name in names && it.delete() }
    }

    /** Borra ya las miniaturas de estas claves (mensajes o conversaciones eliminados). */
    fun delete(keys: Collection<String>) {
        keys.forEach { key -> fileFor(key)?.delete() }
    }

    companion object {
        fun dirIn(filesDir: File): File = File(filesDir, "thumbs")
    }
}
