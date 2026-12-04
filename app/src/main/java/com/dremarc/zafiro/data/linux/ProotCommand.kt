package com.dremarc.zafiro.data.linux

import java.io.File

/** Disposición de ficheros del motor bajo filesDir/linux. */
internal class LinuxLayout(val baseDir: File) {
    val runtimeDir = File(baseDir, "runtime")
    val proot = File(runtimeDir, "proot")
    val loader = File(runtimeDir, "loader")
    val rootfs = File(baseDir, "rootfs")
    /** Dentro del rootfs: los enlaces de link2symlink deben resolverse desde Ubuntu. */
    val l2sDir = File(rootfs, ".l2s")
    val rootfsPartial = File(baseDir, "rootfs.partial")
    val stateDir = File(baseDir, "state")
    /** Directorio de PRoot para ficheros temporales (sustituye al /data/data/com.termux de su build). */
    val tmpDir = File(baseDir, "tmp")
    /** Metadatos de --link2symlink, fuera del rootfs. */
}

/**
 * Construye argv y entorno de PRoot. Sin Android: testeable en JVM.
 * Banderas tomadas de proot-distro (termux/proot-distro, proot_distro/commands/login/proot_cmd.py),
 * que usa para distros no-Termux: --change-id, --link2symlink, --sysvipc, -L, --kill-on-exit,
 * y binds de /dev, /proc y /sys.
 */
internal object ProotCommand {
    const val GUEST_HOME = "/root"
    const val GUEST_PATH = "/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    /** Entorno dentro de Ubuntu. Se aplica con `env -i`, así no hereda variables del host. */
    fun guestEnv(): List<String> = listOf(
        "HOME=$GUEST_HOME",
        "USER=root",
        "LOGNAME=root",
        "LANG=C.UTF-8",
        "TERM=xterm-256color",
        "TMPDIR=/tmp",
        "PATH=$GUEST_PATH",
    )

    private val HOST_ONLY = listOf("LD_LIBRARY_PATH", "PROOT_LOADER", "PROOT_TMP_DIR", "PROOT_L2S_DIR")

    /** Entorno del proceso PRoot en el host. */
    fun hostEnv(layout: LinuxLayout): List<String> = listOf(
        "PATH=/system/bin",
        "LD_LIBRARY_PATH=${layout.runtimeDir.path}",
        "PROOT_LOADER=${layout.loader.path}",
        "PROOT_TMP_DIR=${layout.tmpDir.path}",
        "PROOT_L2S_DIR=${layout.l2sDir.path}",
    )

    /**
     * Shell de login interactiva dentro de Ubuntu. argv[0] es el propio PRoot.
     * Con [inherit] no se usa `env -i`: las claves llegan por el entorno del proceso y nunca
     * aparecen en los argumentos; solo se quitan las variables propias de PRoot.
     */
    fun loginShell(layout: LinuxLayout, inherit: Boolean = false): List<String> {
        return prootArgs(layout) + "/usr/bin/env" + cleanEnv(inherit) + guestEnv() + listOf("/bin/bash", "-l")
    }

    /** Ejecuta [script] con bash dentro de Ubuntu, sin TTY. El script va como un solo argumento. */
    fun guestScript(layout: LinuxLayout, script: String): List<String> =
        prootArgs(layout) + listOf("/usr/bin/env", "-i") + guestEnv() +
            listOf("/bin/bash", "-o", "pipefail", "-c", script)

    /** Ejecuta un programa dentro de Ubuntu sin shell: cada argumento llega tal cual. */
    fun guestExec(layout: LinuxLayout, argv: List<String>, cwd: String = GUEST_HOME, inherit: Boolean = false): List<String> =
        prootArgs(layout, cwd) + "/usr/bin/env" + cleanEnv(inherit) + guestEnv() + argv

    private fun cleanEnv(inherit: Boolean): List<String> =
        if (inherit) HOST_ONLY.flatMap { listOf("-u", it) } else listOf("-i")

    private fun prootArgs(layout: LinuxLayout, cwd: String = GUEST_HOME): List<String> = listOf(
        layout.proot.path,
        "--kill-on-exit",
        "--link2symlink",
        "--sysvipc",
        "-L",
        // uid 0 dentro del guest; en el host sigue siendo el uid de la app.
        "--change-id=0:0",
        "--rootfs=${layout.rootfs.path}",
        "--cwd=$cwd",
        "--bind=/dev",
        "--bind=/proc",
        "--bind=/sys",
    )

    /** Convierte entradas "CLAVE=valor" en pares para ProcessBuilder. */
    fun toPairs(entries: List<String>): Map<String, String> =
        entries.associate { it.substringBefore('=') to it.substringAfter('=') }
}
