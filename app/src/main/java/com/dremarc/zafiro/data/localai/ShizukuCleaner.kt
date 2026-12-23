package com.dremarc.zafiro.data.localai

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import com.dremarc.zafiro.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

private const val PS = IBinder.FIRST_CALL_TRANSACTION
private const val ACTIVITIES = IBinder.FIRST_CALL_TRANSACTION + 1
private const val AUDIO = IBinder.FIRST_CALL_TRANSACTION + 2
private const val FORCE_STOP = IBinder.FIRST_CALL_TRANSACTION + 3
private const val DESTROY = IBinder.FIRST_CALL_TRANSACTION + 16777114
private const val MAX_OUTPUT = 200_000

class ForceStopService : Binder() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        val output = when (code) {
            DESTROY -> exitProcess(0)
            PS -> run(listOf("/system/bin/ps", "-A", "-o", "NAME")) { true }
            ACTIVITIES -> run(listOf("/system/bin/dumpsys", "activity", "activities")) {
                "ResumedActivity" in it || "Hist " in it
            }
            AUDIO -> run(listOf("/system/bin/dumpsys", "audio")) {
                "players:" in it || "AudioPlaybackConfiguration" in it
            }
            FORCE_STOP -> {
                val name = data.readString().orEmpty()
                val user = data.readInt()
                if (RamSelection.isValidPackage(name) && user >= 0) {
                    run(listOf("/system/bin/am", "force-stop", "--user", user.toString(), name)) { true }
                } else {
                    null
                }
            }
            else -> return super.onTransact(code, data, reply, flags)
        }
        reply?.writeString(output)
        return true
    }

    private fun run(command: List<String>, keep: (String) -> Boolean): String? = runCatching {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val out = StringBuilder()
        process.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { if (keep(it) && out.length < MAX_OUTPUT) out.appendLine(it) }
        }
        val finished = process.waitFor(10, TimeUnit.SECONDS)
        if (finished && process.exitValue() == 0) out.toString() else null
    }.getOrNull()
}

class ShizukuShell(private val binder: IBinder) {
    fun processes(): String? = call(PS)

    fun activities(): String? = call(ACTIVITIES)

    fun audio(): String? = call(AUDIO)

    fun forceStop(packageName: String): Boolean = call(FORCE_STOP) {
        it.writeString(packageName)
        it.writeInt(Process.myUid() / 100_000)
    } != null

    private fun call(code: Int, write: (Parcel) -> Unit = {}): String? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            write(data)
            if (binder.transact(code, data, reply, 0)) reply.readString() else null
        } catch (e: Exception) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}

object ShizukuCleaner {
    const val REQUEST_CODE = 7301

    fun running(): Boolean = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

    fun granted(): Boolean =
        running() && runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun requestPermission() {
        if (running()) runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    suspend fun <T> use(context: Context, block: suspend (ShizukuShell) -> T): T? {
        val connected = CompletableDeferred<IBinder>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service != null) connected.complete(service)
            }

            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ForceStopService::class.java.name))
            .daemon(false)
            .processNameSuffix("cleaner")
            .version(BuildConfig.VERSION_CODE)
        if (runCatching { Shizuku.bindUserService(args, connection) }.isFailure) return null
        return try {
            val binder = withTimeoutOrNull(10_000) { connected.await() } ?: return null
            block(ShizukuShell(binder))
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }
}
