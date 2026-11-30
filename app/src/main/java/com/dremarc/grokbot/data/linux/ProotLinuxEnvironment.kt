package com.dremarc.grokbot.data.linux

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Instala Ubuntu 26.04.1 arm64 dentro de la app con PRoot y le añade Claude Code.
 * Cada paso deja un marcador en filesDir/linux/state, así un reintento salta lo ya hecho.
 * Requiere targetSdk 28 para ejecutar binarios desde filesDir.
 */
class ProotLinuxEnvironment(context: Context, private val httpClient: OkHttpClient) : LinuxEnvironment {

    private val appContext = context.applicationContext
    private val layout = LinuxLayout(File(context.filesDir, "linux"))
    private val downloadDir = File(context.cacheDir, "linux-download")
    private val mutex = Mutex()

    private val _state = MutableStateFlow<SetupState>(
        if (isReadyOnDisk()) SetupState.Ready else SetupState.NotInstalled,
    )
    override val state: StateFlow<SetupState> = _state

    override suspend fun install() {
        mutex.withLock {
            if (isReadyOnDisk()) {
                _state.value = SetupState.Ready
                return
            }
            try {
                withContext(Dispatchers.IO) {
                    prepareRuntime()
                    prepareRootfs()
                    prepareGuestConfig()
                    prepareGuestPackages()
                    prepareClaudeCode()
                }
                _state.value = SetupState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinuxSetupException) {
                _state.value = SetupState.Failed(e.message ?: "Error desconocido al instalar Linux.")
            } catch (e: IOException) {
                _state.value = SetupState.Failed(
                    "Error de disco o red: ${e.message ?: "sin detalle"}. Pulsa reintentar.",
                )
            } catch (e: Exception) {
                _state.value = SetupState.Failed("Error inesperado (${e.javaClass.simpleName}). Pulsa reintentar.")
            }
        }
    }

    override fun launchSpec(): LaunchSpec {
        check(_state.value == SetupState.Ready) { "Ubuntu todavía no está instalado." }
        return LaunchSpec(
            executable = layout.proot.path,
            args = ProotCommand.loginShell(layout),
            env = ProotCommand.hostEnv(layout),
            cwd = layout.baseDir.path,
        )
    }

    /** Proceso sin TTY dentro de Ubuntu. Válido solo en estado [SetupState.Ready]. */
    fun guestProcess(argv: List<String>): ProcessBuilder {
        val builder = ProcessBuilder(ProotCommand.guestExec(layout, argv))
        builder.environment().clear()
        builder.environment().putAll(ProotCommand.toPairs(ProotCommand.hostEnv(layout)))
        return builder
    }

    // Marcadores

    private fun marker(step: String) = File(layout.stateDir, "$step.ok")

    private fun isDone(step: String) = marker(step).isFile

    private fun markDone(step: String) {
        layout.stateDir.mkdirs()
        marker(step).writeText(System.currentTimeMillis().toString())
    }

    private fun isReadyOnDisk(): Boolean =
        STEPS.all { isDone(it) } && isRuntimeCurrent() && layout.proot.isFile && layout.rootfs.isDirectory

    private fun runtimeSignature() = LinuxSources.RUNTIME_FILES.joinToString(",") { it.sha256 }

    private fun isRuntimeCurrent() = isDone("runtime") && marker("runtime").readText() == runtimeSignature()

    private fun report(step: String, progress: Float?) {
        _state.value = SetupState.Working(step, progress)
    }

    // Pasos

    /** Copia proot, loader y bibliotecas desde assets y comprueba su SHA-256. */
    private fun prepareRuntime() {
        if (isRuntimeCurrent() && LinuxSources.RUNTIME_FILES.all { File(layout.runtimeDir, it.name).isFile }) return
        report("Preparando PRoot", null)
        layout.runtimeDir.mkdirs()
        layout.tmpDir.mkdirs()
        for (file in LinuxSources.RUNTIME_FILES) {
            val dest = File(layout.runtimeDir, file.name)
            if (!dest.isFile || sha256Hex(dest) != file.sha256) {
                val tmp = File(layout.runtimeDir, "${file.name}.tmp")
                appContext.assets.open(file.assetPath).use { input ->
                    FileOutputStream(tmp).use { input.copyTo(it) }
                }
                if (sha256Hex(tmp) != file.sha256) {
                    tmp.delete()
                    throw LinuxSetupException(
                        "El componente ${file.name} incluido en la app no coincide con su SHA-256.",
                    )
                }
                if (!tmp.renameTo(dest)) {
                    tmp.delete()
                    throw LinuxSetupException("No se pudo instalar ${file.name}.")
                }
            }
            dest.setReadable(true, false)
            dest.setExecutable(file.executable, false)
        }
        markDone("runtime")
        marker("runtime").writeText(runtimeSignature())
    }

    /** Descarga Ubuntu base, verifica SHA-256 y extrae en rootfs.partial antes de activarlo. */
    private fun prepareRootfs() {
        if (isDone("rootfs") && layout.rootfs.isDirectory) return
        val archive = downloadUbuntu()
        report("Extrayendo Ubuntu 26.04.1", 0f)
        deleteTree(layout.rootfsPartial)
        TarGzExtractor(layout.rootfsPartial).extract(archive) {
            report("Extrayendo Ubuntu 26.04.1", it.coerceIn(0f, 1f))
        }
        deleteTree(layout.rootfs)
        if (!layout.rootfsPartial.renameTo(layout.rootfs)) {
            throw LinuxSetupException("No se pudo activar el sistema Ubuntu extraído.")
        }
        markDone("rootfs")
        archive.delete()
    }

    /** Descarga con reanudación (Range). Solo se acepta si el SHA-256 coincide. */
    private fun downloadUbuntu(): File {
        downloadDir.mkdirs()
        val archive = File(downloadDir, LinuxSources.UBUNTU_FILE)
        if (archive.isFile && archive.length() == LinuxSources.UBUNTU_SIZE &&
            sha256Hex(archive) == LinuxSources.UBUNTU_SHA256
        ) {
            return archive
        }
        archive.delete()

        val part = File(downloadDir, "${LinuxSources.UBUNTU_FILE}.part")
        val offset = if (part.isFile && part.length() in 1 until LinuxSources.UBUNTU_SIZE) part.length() else 0L
        report(DOWNLOAD_STEP, offset.toFloat() / LinuxSources.UBUNTU_SIZE)

        val request = Request.Builder()
            .url(LinuxSources.UBUNTU_URL)
            .apply { if (offset > 0) header("Range", "bytes=$offset-") }
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.code == 416) {
                part.delete()
                throw LinuxSetupException("La descarga parcial de Ubuntu no es válida. Pulsa reintentar.")
            }
            if (!response.isSuccessful) {
                throw LinuxSetupException(
                    "No se pudo descargar Ubuntu (HTTP ${response.code}). Comprueba la conexión y reintenta.",
                )
            }
            val append = response.code == 206 && offset > 0
            val body = response.body ?: throw LinuxSetupException("La descarga de Ubuntu llegó vacía.")
            var written = if (append) offset else 0L
            FileOutputStream(part, append).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        written += read
                        report(DOWNLOAD_STEP, (written.toFloat() / LinuxSources.UBUNTU_SIZE).coerceIn(0f, 1f))
                    }
                }
            }
        }

        if (part.length() != LinuxSources.UBUNTU_SIZE || sha256Hex(part) != LinuxSources.UBUNTU_SHA256) {
            part.delete()
            throw LinuxSetupException(
                "La descarga de Ubuntu no coincide con su SHA-256 publicado. Se borra y se repetirá al reintentar.",
            )
        }
        if (!part.renameTo(archive)) throw LinuxSetupException("No se pudo guardar la descarga de Ubuntu.")
        return archive
    }

    /** resolv.conf y hosts como ficheros regulares, sustituyendo cualquier enlace. */
    private fun prepareGuestConfig() {
        if (isDone("config")) return
        report("Configurando red y directorios", null)
        layout.l2sDir.mkdirs()
        val etc = File(layout.rootfs, "etc")
        etc.mkdirs()
        replaceRegularFile(File(etc, "resolv.conf"), LinuxSources.RESOLV_CONF)
        replaceRegularFile(File(etc, "hosts"), LinuxSources.HOSTS)
        File(layout.rootfs, "root").mkdirs()
        File(layout.rootfs, "tmp").mkdirs()
        markDone("config")
    }

    private fun replaceRegularFile(file: File, content: String) {
        Files.deleteIfExists(file.toPath())
        file.writeText(content)
    }

    private suspend fun prepareGuestPackages() {
        if (isDone("packages")) return
        runInGuest(
            label = "Instalando curl y certificados en Ubuntu",
            script = "export DEBIAN_FRONTEND=noninteractive && dpkg --configure -a && apt-get update && " +
                "apt-get install -y --no-install-recommends curl ca-certificates",
            timeoutMinutes = GUEST_TIMEOUT_MIN,
            errorPrefix = "No se pudo instalar curl y certificados en Ubuntu",
        )
        markDone("packages")
    }

    /** Ejecuta el instalador oficial sin modificarlo y comprueba que `claude --version` responde. */
    private suspend fun prepareClaudeCode() {
        if (isDone("claude")) return
        runInGuest(
            label = "Instalando Claude Code con el instalador oficial",
            script = "curl -fsSL ${LinuxSources.CLAUDE_INSTALL_URL} | bash && claude --version",
            timeoutMinutes = GUEST_TIMEOUT_MIN,
            errorPrefix = "No se pudo instalar Claude Code",
        )
        markDone("claude")
    }

    /** Lanza un script dentro de Ubuntu. Solo guarda las últimas líneas para el mensaje de error. */
    private suspend fun runInGuest(label: String, script: String, timeoutMinutes: Long, errorPrefix: String) {
        report(label, null)
        val builder = ProcessBuilder(ProotCommand.guestScript(layout, script)).redirectErrorStream(true)
        builder.environment().clear()
        builder.environment().putAll(ProotCommand.toPairs(ProotCommand.hostEnv(layout)))
        val process = try {
            builder.start()
        } catch (e: IOException) {
            throw LinuxSetupException("No se pudo iniciar PRoot: ${e.message ?: "sin detalle"}")
        }

        val timedOut = AtomicBoolean(false)
        val tail = ArrayDeque<String>()
        try {
            coroutineScope {
                val watchdog = launch {
                    delay(TimeUnit.MINUTES.toMillis(timeoutMinutes))
                    timedOut.set(true)
                    process.destroyForcibly()
                }
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        if (tail.size >= TAIL_LINES) tail.removeFirst()
                        tail.addLast(line.take(LINE_CHARS))
                    }
                }
                val code = process.waitFor()
                watchdog.cancel()
                when {
                    timedOut.get() -> throw LinuxSetupException(
                        "$errorPrefix: se agotó el tiempo ($timeoutMinutes min). Pulsa reintentar.",
                    )
                    code != 0 -> throw LinuxSetupException(
                        "$errorPrefix (código $code): ${tail.takeLast(4).joinToString(" | ").take(ERROR_CHARS)}",
                    )
                }
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    companion object {
        private val STEPS = listOf("runtime", "rootfs", "config", "packages", "claude")
        private const val DOWNLOAD_STEP = "Descargando Ubuntu 26.04.1 (arm64)"
        private const val BUFFER = 64 * 1024
        private const val GUEST_TIMEOUT_MIN = 30L
        private const val TAIL_LINES = 20
        private const val LINE_CHARS = 200
        private const val ERROR_CHARS = 400
    }
}
