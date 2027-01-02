package com.dremarc.zafiro.data.storage

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** Dónde buscar y qué se considera "lo que está en uso". Todo son datos: se prueba con carpetas temporales. */
data class CleanLayout(
    val filesDir: File,
    val cacheDir: File,
    /** Carpeta del motor de IA en uso, p. ej. "engine-b13665". */
    val activeEngineDir: String,
    /** Todos los .gguf que esta versión de la app conoce (el activo y el otro). Los demás son de versiones viejas. */
    val knownModelFiles: Set<String>,
    /** Carpeta del modelo Vosk en uso, p. ej. "vosk-model-small-es-0.42". */
    val activeVoskModel: String,
)

object StorageCleaner {
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** Borra [file] sin seguir enlaces simbólicos (un enlace se borra, nunca su destino). Devuelve los bytes liberados. */
    fun deleteTree(file: File): Long {
        val root = file.toPath()
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return 0
        var freed = 0L
        Files.walkFileTree(
            root,
            object : SimpleFileVisitor<java.nio.file.Path>() {
                override fun visitFile(f: java.nio.file.Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!attrs.isSymbolicLink) freed += attrs.size()
                    runCatching { Files.delete(f) }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(f: java.nio.file.Path, exc: IOException) = FileVisitResult.CONTINUE

                override fun postVisitDirectory(d: java.nio.file.Path, exc: IOException?): FileVisitResult {
                    runCatching { Files.delete(d) }
                    return FileVisitResult.CONTINUE
                }
            },
        )
        return freed
    }

    /** Vacía [dir] pero la deja en su sitio. */
    fun clearContents(dir: File): Long = dir.listFiles()?.sumOf(::deleteTree) ?: 0

    /** Borrado manual: solo lo que no son datos del usuario y está marcado como borrable. */
    fun deleteItem(item: StorageItem): Long {
        if (!item.deletable || item.risk == StorageRisk.USER_DATA) return 0
        return item.paths.sumOf { if (item.keepRoots) clearContents(it) else deleteTree(it) }
    }

    /**
     * Limpieza automática de lo que seguro sobra. No toca chats, bases de datos, WhatsApp, notas ni recordatorios,
     * ni el modelo o motor en uso, ni el otro modelo de IA (eso lo decide el usuario). Devuelve los bytes liberados.
     * Lo reciente (menos de un día) se respeta: puede ser una descarga en marcha.
     */
    fun autoClean(layout: CleanLayout, nowMs: Long, apkStale: (File) -> Boolean = { false }): Long {
        var freed = 0L
        val cutoff = nowMs - DAY_MS

        // Caché: APK de actualización ya instalada o vieja, y todo lo que lleve más de un día.
        val apk = File(layout.cacheDir, "update/Z4firo.apk")
        if (apk.isFile && !isLink(apk) && apkStale(apk)) freed += deleteTree(apk)
        freed += deleteOldFiles(layout.cacheDir, cutoff)

        val localAi = File(layout.filesDir, "local-ai")
        if (isRealDir(localAi)) {
            freed += deleteOldFiles(File(localAi, "tmp"), cutoff)
            // Motores de versiones anteriores.
            localAi.listFiles()?.filter { it.name.startsWith("engine-") && it.name != layout.activeEngineDir }
                ?.forEach { freed += deleteTree(it) }
            // Modelos que esta versión ya no conoce (y sus marcas .ok).
            File(localAi, "models").listFiles()?.forEach { f ->
                val base = f.name.removeSuffix(".ok")
                if (f.isFile && !isLink(f) && base !in layout.knownModelFiles && f.lastModified() <= cutoff) freed += deleteTree(f)
            }
            freed += deletePartials(localAi, cutoff, depth = 2)
        }

        val vosk = File(layout.filesDir, "vosk")
        if (isRealDir(vosk)) {
            vosk.listFiles()?.filter { it.name != "lib" && it.name != layout.activeVoskModel }
                ?.forEach { freed += deleteTree(it) }
            freed += deletePartials(vosk, cutoff, depth = 2)
        }

        val linux = File(layout.filesDir, "linux")
        if (isRealDir(linux)) {
            // Extracción a medias que nunca se activó.
            val partial = File(linux, "rootfs.partial")
            if (partial.exists() && !isLink(partial) && partial.lastModified() <= cutoff) freed += deleteTree(partial)
            freed += deletePartials(linux, cutoff, depth = 1)
            freed += deletePartials(File(linux, "runtime"), cutoff, depth = 1)
            // Cachés dentro de Ubuntu (sin pasar por enlaces: el rootfs tiene muchos).
            guestDir(linux, "rootfs/root/.npm/_cacache")?.let { freed += deleteOldFiles(it, cutoff) }
            guestDir(linux, "rootfs/var/cache/apt/archives")?.let { dir ->
                dir.listFiles()?.filter { it.isFile && !isLink(it) && it.name.endsWith(".deb") && it.lastModified() <= cutoff }
                    ?.forEach { freed += deleteTree(it) }
            }
        }
        return freed
    }

    private fun isLink(file: File) = Files.isSymbolicLink(file.toPath())

    private fun isRealDir(file: File) = file.isDirectory && !isLink(file)

    /** [relative] bajo [base] solo si ningún tramo es un enlace simbólico. */
    private fun guestDir(base: File, relative: String): File? {
        var current = base
        for (part in relative.split('/')) {
            current = File(current, part)
            if (isLink(current) || !current.exists()) return null
        }
        return current.takeIf { it.isDirectory }
    }

    /** Borra ficheros no modificados desde [cutoff] bajo [dir] y las carpetas que queden vacías (no [dir]). */
    fun deleteOldFiles(dir: File, cutoff: Long): Long {
        if (!isRealDir(dir)) return 0
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            when {
                isLink(child) -> if (child.lastModified() <= cutoff) deleteTree(child)
                child.isDirectory -> {
                    val wasOld = child.lastModified() <= cutoff
                    freed += deleteOldFiles(child, cutoff)
                    if (wasOld && child.list()?.isEmpty() == true) child.delete()
                }
                child.lastModified() <= cutoff -> freed += deleteTree(child)
            }
        }
        return freed
    }

    /** *.part y *.tmp viejos hasta [depth] niveles, sin entrar en enlaces. */
    private fun deletePartials(dir: File, cutoff: Long, depth: Int): Long {
        if (depth < 0 || !isRealDir(dir)) return 0
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            if (isLink(child)) return@forEach
            if (child.isDirectory) {
                // El sistema Ubuntu es del usuario: ahí no se busca.
                if (child.name != "rootfs") freed += deletePartials(child, cutoff, depth - 1)
            } else if ((child.name.endsWith(".part") || child.name.endsWith(".tmp")) && child.lastModified() <= cutoff) {
                freed += deleteTree(child)
            }
        }
        return freed
    }
}
