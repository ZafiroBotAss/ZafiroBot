package com.dremarc.zafiro.data.voice

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull

object CloudSentences {
    const val MIN_PIECE = AudioTuning.Speech.MIN_PIECE

    fun split(text: String): List<String> {
        val out = ArrayList<String>()
        for (piece in SpeechText.chunks(text)) {
            val last = out.lastOrNull()
            if (last != null && last.length < MIN_PIECE && last.length + 1 + piece.length <= SpeechText.MAX_CHUNK) {
                out[out.lastIndex] = "$last $piece"
            } else {
                out += piece
            }
        }
        return out
    }
}

sealed interface PipelineResult {
    data object Done : PipelineResult
    data class Failed(val index: Int) : PipelineResult
}

class SentencePipeline<A : Any>(
    private val sentences: List<String>,
    private val waitMs: Long,
    private val fetch: suspend (String) -> A?,
    private val play: suspend (Int, A) -> Boolean,
    private val lookahead: Int = LOOKAHEAD,
) {
    suspend fun run(): PipelineResult = coroutineScope {
        val requests = arrayOfNulls<Deferred<A?>>(sentences.size)
        fun request(upTo: Int) {
            for (i in 0..minOf(upTo, sentences.lastIndex)) {
                if (requests[i] == null) requests[i] = async { fetch(sentences[i]) }
            }
        }
        suspend fun failed(index: Int): PipelineResult {
            coroutineContext.job.children.forEach { it.cancel() }
            return PipelineResult.Failed(index)
        }
        for (i in sentences.indices) {
            request(i + lookahead)
            val audio = withTimeoutOrNull(waitMs) { requests[i]!!.await() } ?: return@coroutineScope failed(i)
            if (!play(i, audio)) return@coroutineScope failed(i)
        }
        PipelineResult.Done
    }

    companion object {
        const val LOOKAHEAD = 2
    }
}
