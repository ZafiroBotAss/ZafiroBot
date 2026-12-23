package com.dremarc.zafiro.data.localai

import android.content.Context
import com.dremarc.zafiro.domain.model.AppError
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.NativeLease
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

internal fun serverCommand(binary: String, model: String, port: Int): List<String> = listOf(
    binary,
    "-m", model,
    "--host", "127.0.0.1",
    "--port", port.toString(),
    "-c", "2048",
    "-t", "4",
    "-n", LocalPrompt.MAX_REPLY_TOKENS.toString(),
    "-np", "1",
    "--no-webui",
    "--offline",
    "--log-disable",
)

class LocalServer(
    private val context: Context,
    private val files: LocalAiFiles,
    private val beforeStart: suspend (LocalModelSpec) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val starting = Mutex()
    private val lock = Any()
    private var process: Process? = null
    private var running: String? = null
    private var port = 0
    private var users = 0
    private var stops = 0
    private var idle: Job? = null

    suspend fun open(spec: LocalModelSpec, apiKey: String): NativeLease {
        var opened: NativeLease? = null
        return try {
            withContext(Dispatchers.IO) { acquire(spec, apiKey).also { opened = it } }
        } catch (e: CancellationException) {
            opened?.close()
            throw e
        }
    }

    private suspend fun acquire(spec: LocalModelSpec, apiKey: String): NativeLease =
        starting.withLock {
            synchronized(lock) {
                if (process?.isAlive == true && running == spec.id) return@withLock lease()
            }
            stop()
            val generation = synchronized(lock) { stops }
            killStale()
            beforeStart(spec)
            start(spec, apiKey, generation)
        }

    private suspend fun start(spec: LocalModelSpec, apiKey: String, generation: Int): NativeLease {
        if (!files.engineVerified() || !files.modelVerified(spec)) {
            throw failure(tr("Los archivos de la IA del teléfono están dañados. Bórralos y descárgalos de nuevo."))
        }
        val chosen = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val binary = File(files.engine, LocalAiSpec.SERVER)
        binary.setExecutable(true, true)
        var ready = false
        try {
            synchronized(lock) {
                if (generation != stops) throw failure(tr("La IA del teléfono se apagó."))
                val builder = ProcessBuilder(serverCommand(binary.absolutePath, files.model(spec).absolutePath, chosen))
                    .directory(files.engine)
                    .redirectErrorStream(true)
                    .redirectOutput(File("/dev/null"))
                builder.environment().apply {
                    put("LD_LIBRARY_PATH", files.engine.absolutePath)
                    put("LLAMA_API_KEY", apiKey)
                    put("HOME", context.cacheDir.absolutePath)
                    put("TMPDIR", context.cacheDir.absolutePath)
                }
                process = builder.start()
                running = spec.id
                port = chosen
            }
            waitReady(chosen)
            ready = true
            return synchronized(lock) {
                if (generation != stops) throw failure(tr("La IA del teléfono se apagó."))
                lease()
            }
        } catch (e: IOException) {
            throw failure(tr("No se pudo arrancar la IA del teléfono."))
        } finally {
            if (!ready) stop()
        }
    }

    private suspend fun waitReady(port: Int) {
        val health = Request.Builder().url("http://127.0.0.1:$port/health").build()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT_S)
        while (System.nanoTime() < deadline) {
            if (synchronized(lock) { process?.isAlive } != true) break
            val ok = runCatching { CLIENT.newCall(health).execute().use { it.isSuccessful } }.getOrDefault(false)
            if (ok && synchronized(lock) { process?.isAlive } == true) return
            delay(300)
        }
        throw failure(tr("No se pudo arrancar la IA del teléfono."))
    }

    private fun failure(message: String) = ChatException(AppError.Unavailable(message))

    private fun lease(): NativeLease {
        idle?.cancel()
        users++
        val generation = stops
        return object : NativeLease {
            override val baseUrl = "http://127.0.0.1:$port/v1"
            private var closed = false

            override fun close() = synchronized(lock) {
                if (closed || generation != stops) return
                closed = true
                users--
                if (users > 0) return
                idle?.cancel()
                idle = scope.launch {
                    delay(IDLE_STOP_MS)
                    synchronized(lock) { if (users == 0 && generation == stops) stop() }
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stops++
            idle?.cancel()
            idle = null
            process?.destroyForcibly()
            process = null
            running = null
            users = 0
        }
    }

    fun killStale() {
        synchronized(lock) {
            if (process?.isAlive == true) return
            val prefix = files.root.absolutePath
            File("/proc").listFiles()?.forEach { entry ->
                val pid = entry.name.toIntOrNull() ?: return@forEach
                val command = runCatching { File(entry, "cmdline").readText().substringBefore('\u0000') }.getOrNull()
                if (command != null && command.startsWith(prefix)) android.os.Process.killProcess(pid)
            }
        }
    }

    private companion object {
        const val START_TIMEOUT_S = 90L
        const val IDLE_STOP_MS = 3 * 60_000L

        val CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder().proxy(Proxy.NO_PROXY).callTimeout(2, TimeUnit.SECONDS).build()
        }
    }
}
