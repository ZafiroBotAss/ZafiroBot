package com.dremarc.zafiro.data.localai

import android.content.Context
import java.io.File
import java.security.MessageDigest

class LocalAiFiles(context: Context) {
    val root = File(context.filesDir, "local-ai")
    val tmp = File(root, "tmp")
    val engine = File(root, "engine-${LocalAiSpec.ENGINE_VERSION}")

    fun model(spec: LocalModelSpec) = File(root, "models/${spec.file}")

    private fun marker(spec: LocalModelSpec) = File(root, "models/${spec.file}.ok")

    fun engineInstalled(): Boolean = LocalAiSpec.ENGINE_FILES.keys.all { File(engine, it).isFile }

    fun modelInstalled(spec: LocalModelSpec): Boolean = model(spec).length() == spec.size && marker(spec).isFile

    fun installed(spec: LocalModelSpec): Boolean = engineInstalled() && modelInstalled(spec)

    fun engineVerified(folder: File = engine): Boolean = LocalAiSpec.ENGINE_FILES.all { (name, hash) ->
        val file = File(folder, name)
        file.isFile && sha256(file) == hash
    }

    fun markVerified(spec: LocalModelSpec) = marker(spec).writeText(stamp(spec))

    fun modelVerified(spec: LocalModelSpec): Boolean {
        if (!modelInstalled(spec)) return false
        if (marker(spec).readText() == stamp(spec)) return true
        if (sha256(model(spec)) != spec.sha256) return false
        markVerified(spec)
        return true
    }

    private fun stamp(spec: LocalModelSpec) = "${spec.sha256}:${model(spec).length()}:${model(spec).lastModified()}"

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
