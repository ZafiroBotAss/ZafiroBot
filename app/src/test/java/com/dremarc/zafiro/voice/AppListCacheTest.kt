package com.dremarc.zafiro.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La lista de apps nunca se calcula en el hilo de quien la pide y no se recalcula a cada orden. */
class AppListCacheTest {
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "apps-loader") }
    private val loader = executor.asCoroutineDispatcher()
    private var clock = 0L
    private val cache = AppListCache<String>(ttlMs = 1_000, now = { clock })
    private val loads = AtomicInteger()
    private val threads = mutableListOf<String>()

    @After fun tearDown() = executor.shutdownNow().let { }

    private fun load(): List<String> {
        loads.incrementAndGet()
        threads += Thread.currentThread().name
        return listOf("Claude", "Chrome")
    }

    @Test fun loadsOffTheCallerThread() = runBlocking {
        val caller = Thread.currentThread().name
        assertEquals(listOf("Claude", "Chrome"), cache.get(loader) { load() })
        // El depurador de corrutinas puede añadir «@coroutine#n» al nombre del hilo.
        assertEquals(listOf("apps-loader"), threads.map { it.substringBefore(" @coroutine") })
        assertNotEquals(caller, threads.single())
    }

    @Test fun secondAskWithinTtlDoesNotLoadAgain() = runBlocking {
        cache.get(loader) { load() }
        clock = 999
        cache.get(loader) { load() }
        assertEquals(1, loads.get())
    }

    @Test fun expiredListIsLoadedAgain() = runBlocking {
        cache.get(loader) { load() }
        clock = 1_000
        assertNull(cache.fresh())
        cache.get(loader) { load() }
        assertEquals(2, loads.get())
    }

    @Test fun invalidateForcesANewLoad() = runBlocking {
        cache.get(loader) { load() }
        cache.invalidate()
        assertNull(cache.fresh())
        cache.get(loader) { load() }
        assertEquals(2, loads.get())
    }

    @Test fun invalidatedWhileLoadingIsNotKept() = runBlocking {
        cache.get(loader) { cache.invalidate(); load() }
        assertNull(cache.fresh())
        cache.get(loader) { load() }
        assertEquals(2, loads.get())
    }

    @Test fun clockGoingBackwardsCountsAsExpired() = runBlocking {
        clock = 5_000
        cache.get(loader) { load() }
        clock = 100
        assertNull(cache.fresh())
    }

    @Test fun manyAsksAtOnceLoadOnce() = runBlocking {
        val all = (1..6).map { async(Dispatchers.Default) { cache.get(loader) { Thread.sleep(30); load() } } }.awaitAll()
        assertEquals(1, loads.get())
        all.forEach { assertEquals(listOf("Claude", "Chrome"), it) }
    }
}
