package com.dremarc.zafiro.data.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class SentencePipelineTest {

    @Test
    fun playsInOrderEvenWhenLaterRepliesArriveFirst() = runBlocking {
        val played = Collections.synchronizedList(ArrayList<Int>())
        val result = SentencePipeline(
            listOf("a", "b", "c"),
            waitMs = 1_000,
            fetch = { s ->
                delay(if (s == "a") 120L else 5L)
                s.toByteArray()
            },
            play = { i, _ ->
                played += i
                true
            },
        ).run()
        assertEquals(PipelineResult.Done, result)
        assertEquals(listOf(0, 1, 2), played)
    }

    @Test
    fun nextSentenceIsRequestedWhileOneIsPlaying() = runBlocking {
        val requested = Collections.synchronizedList(ArrayList<String>())
        var requestedWhilePlayingFirst = emptyList<String>()
        SentencePipeline(
            listOf("a", "b", "c", "d"),
            waitMs = 1_000,
            fetch = { s ->
                requested += s
                s.toByteArray()
            },
            play = { i, _ ->
                if (i == 0) {
                    delay(30)
                    requestedWhilePlayingFirst = requested.toList()
                }
                true
            },
        ).run()
        assertTrue("b" in requestedWhilePlayingFirst)
        assertEquals(listOf("a", "b", "c", "d"), requested.toList())
    }

    @Test
    fun slowSentenceFailsAtItsIndexAndLaterOnesAreNotPlayed() = runBlocking {
        val played = ArrayList<Int>()
        val result = SentencePipeline(
            listOf("a", "b", "c"),
            waitMs = 50,
            fetch = { s ->
                if (s == "b") delay(5_000)
                s.toByteArray()
            },
            play = { i, _ ->
                played += i
                true
            },
        ).run()
        assertEquals(PipelineResult.Failed(1), result)
        assertEquals(listOf(0), played)
    }

    @Test
    fun missingAudioOrPlayerErrorFails() = runBlocking {
        val none = SentencePipeline<ByteArray>(listOf("a", "b"), 100, { null }, { _, _ -> true }).run()
        assertEquals(PipelineResult.Failed(0), none)
        val broken = SentencePipeline(listOf("a", "b"), 100, { it.toByteArray() }, { i, _ -> i == 0 }).run()
        assertEquals(PipelineResult.Failed(1), broken)
    }

    @Test
    fun cancellingStopsPendingRequestsAndPlayback() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finished = ArrayList<String>()
        val job = async {
            SentencePipeline(
                listOf("a", "b", "c"),
                waitMs = 10_000,
                fetch = { s ->
                    try {
                        if (s != "a") delay(10_000)
                        s.toByteArray()
                    } finally {
                        synchronized(finished) { finished += s }
                    }
                },
                play = { _, _ ->
                    started.complete(Unit)
                    delay(10_000)
                    true
                },
            ).run()
        }
        started.await()
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(setOf("a", "b", "c"), synchronized(finished) { finished.toSet() })
    }

    @Test
    fun splitMergesTinyPiecesAndKeepsSentences() {
        assertEquals(listOf("Sí. Claro que sí, con gusto."), CloudSentences.split("Sí. Claro que sí, con gusto."))
        val long = "Esta es una frase bastante larga para quedar sola. Y esta es otra frase igual de larga que la primera."
        assertEquals(2, CloudSentences.split(long).size)
        assertTrue(CloudSentences.split("").isEmpty())
    }
}
