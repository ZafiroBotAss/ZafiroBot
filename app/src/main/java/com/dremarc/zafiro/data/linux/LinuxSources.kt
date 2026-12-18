package com.dremarc.zafiro.data.linux

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/** Error con mensaje ya redactado en español para la interfaz. */
internal class LinuxSetupException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Fuentes fijadas del motor Linux. Verificadas el 30/11/2026:
 * - Ubuntu 26.04.1 base arm64: cdimage.ubuntu.com, hash en su SHA256SUMS.
 * - proot 5.1.107.102, libtalloc 2.5.0 y libandroid-shmem 0.7 (aarch64): paquetes de
 *   packages.termux.dev, hash del .deb en su índice Packages. Los ficheros de assets son los
 *   extraídos de esos .deb. proot upstream (proot-me/proot) es GPL-2.0 y su release 5.5.0
 *   no publica binario aarch64.
 * - Claude Code: instalador oficial https://claude.ai/install.sh, sin modificar. Se ejecuta
 *   dentro de Ubuntu; él verifica su propio binario contra el manifest firmado.
 */
internal object LinuxSources {
    const val UBUNTU_URL =
        "https://cdimage.ubuntu.com/ubuntu-base/releases/26.04.1/release/ubuntu-base-26.04.1-base-arm64.tar.gz"
    const val UBUNTU_SHA256 = "5a1906794ced63a71a8119c3f211ef5f0bbe0a243001b4bbd41fdf80c5b219fd"
    const val UBUNTU_SIZE = 35092106L
    const val UBUNTU_FILE = "ubuntu-base-26.04.1-arm64.tar.gz"

    const val CLAUDE_INSTALL_URL = "https://claude.ai/install.sh"

    /** Node.js 24 LTS para las herramientas de IA; hash de su SHASUMS256.txt (verificado el 30/11/2026). */
    const val NODE_URL = "https://nodejs.org/dist/v24.22.3/node-v24.22.3-linux-arm64.tar.gz"
    const val NODE_SHA256 = "261af2af250dfd7e9f25cf151d1b2713a0adf8f10a9ad116c4947f68627affe8"

    /** Ficheros de assets/linux/arm64, instalados en runtime/ con su SHA-256. */
    val RUNTIME_FILES = listOf(
        RuntimeFile("proot", "3621937c1c5a98d0d39ca599af573a6bc15128690606d535e8b05da00cec4f41", executable = true),
        RuntimeFile("loader", "1da54355333cca3fb6ee10e3b82a24df24fb230c99241ce83809bf9e240609b5", executable = true),
        RuntimeFile("libtalloc.so.2", "742b438c4d09e276985a61d44164c9de207b6d8cc268f3018cb3001961bcb309"),
        RuntimeFile("libandroid-shmem.so", "84475798e07c8174dbbfaec70a827fdb02f19ffa69a589380c13e7507fd0e731"),
    )

    /** T-Code (editor para terminal): binario arm64 estático incluido en assets, de la rama termux de tcode-rs (59863db). */
    const val TCODE_ASSET = "linux/arm64/tcode"
    const val TCODE_SHA256 = "060c983401863251aa5e182ae5406726990ff9af3cb04ea80f4626c52f196118"

    /** DNS públicos: Android no expone su resolver a apps sin permisos. Sin verificar en dispositivo. */
    const val RESOLV_CONF = "nameserver 8.8.8.8\nnameserver 1.1.1.1\n"
    const val HOSTS = "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n"
}

internal data class RuntimeFile(
    val name: String,
    val sha256: String,
    val executable: Boolean = false,
) {
    val assetPath: String get() = "linux/arm64/$name"
}

internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

/** Borra un árbol sin seguir enlaces simbólicos: un enlace se borra, nunca su destino. */
internal fun deleteTree(dir: File) {
    val path: Path = dir.toPath()
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
    Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.delete(file)
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(directory: Path, exc: IOException?): FileVisitResult {
            if (exc != null) throw exc
            Files.delete(directory)
            return FileVisitResult.CONTINUE
        }
    })
}
