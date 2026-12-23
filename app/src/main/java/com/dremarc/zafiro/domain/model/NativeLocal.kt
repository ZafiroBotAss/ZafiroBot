package com.dremarc.zafiro.domain.model

interface NativeLocalEngine {
    val apiKey: String
    val model: String
    suspend fun open(): NativeLease
}

interface NativeLease : AutoCloseable {
    val baseUrl: String
    override fun close()
}

object NativeLocal {
    @Volatile
    var engine: NativeLocalEngine? = null
}
