package com.dremarc.zafiro.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class StorageTest {
    @get:Rule val tmp = TemporaryFolder()

    private val now = 10L * StorageCleaner.DAY_MS
    private val old = now - 3 * StorageCleaner.DAY_MS
    private val fresh = now - 1000

    private fun file(dir: File, path: String, size: Int = 100, modified: Long = old): File {
        val f = File(dir, path)
        f.parentFile!!.mkdirs()
        f.writeBytes(ByteArray(size))
        f.setLastModified(modified)
        return f
    }

    private fun layout(files: File, cache: File) = CleanLayout(
        filesDir = files, cacheDir = cache, activeEngineDir = "engine-b2",
        knownModelFiles = setOf("a.gguf", "b.gguf"), activeVoskModel = "vosk-model-new",
    )

    @Test
    fun sizeIgnoresSymlinks() {
        val outside = tmp.newFolder("outside")
        file(outside, "big.bin", 5000)
        val dir = tmp.newFolder("dir")
        file(dir, "a.bin", 10)
        Files.createSymbolicLink(File(dir, "link").toPath(), outside.toPath())
        Files.createSymbolicLink(File(dir, "flink").toPath(), File(outside, "big.bin").toPath())
        assertEquals(10L, StorageUsage.sizeOf(dir))
    }

    @Test
    fun measureSortsBySizeDescending() {
        val a = tmp.newFolder("a"); file(a, "x", 10)
        val b = tmp.newFolder("b"); file(b, "x", 500)
        val items = listOf(
            StorageItem("a", "A", listOf(a), false, StorageRisk.USER_DATA),
            StorageItem("b", "B", listOf(b, b), true, StorageRisk.REDOWNLOADABLE),
        )
        val result = StorageUsage.measure(items)
        assertEquals(listOf("b", "a"), result.map { it.item.id })
        assertEquals(500L, result[0].bytes)
    }

    @Test
    fun deleteTreeNeverFollowsLinks() {
        val outside = tmp.newFolder("outside")
        val keep = file(outside, "keep.bin", 50)
        val dir = tmp.newFolder("dir")
        Files.createSymbolicLink(File(dir, "link").toPath(), outside.toPath())
        StorageCleaner.deleteTree(dir)
        assertFalse(dir.exists())
        assertTrue(keep.exists())
    }

    @Test
    fun deleteItemRefusesUserDataAndNonDeletable() {
        val d = tmp.newFolder("chats"); file(d, "zafiro.db", 100)
        val user = StorageItem("db", "Chats", listOf(d), true, StorageRisk.USER_DATA)
        val locked = StorageItem("x", "X", listOf(d), false, StorageRisk.REDOWNLOADABLE)
        assertEquals(0L, StorageCleaner.deleteItem(user))
        assertEquals(0L, StorageCleaner.deleteItem(locked))
        assertTrue(File(d, "zafiro.db").exists())
    }

    @Test
    fun deleteItemKeepsRootWhenAsked() {
        val d = tmp.newFolder("generated"); file(d, "i.png", 100)
        val item = StorageItem("g", "G", listOf(d), true, StorageRisk.REDOWNLOADABLE, keepRoots = true)
        assertEquals(100L, StorageCleaner.deleteItem(item))
        assertTrue(d.isDirectory)
        assertEquals(0, d.list()!!.size)
    }

    @Test
    fun autoCleanRemovesOnlySafeThings() {
        val files = tmp.newFolder("files")
        val cache = tmp.newFolder("cache")

        // Debe desaparecer.
        val oldCache = file(cache, "img/old.bin")
        val staleApk = file(cache, "update/Z4firo.apk", modified = fresh)
        val oldPartial = file(files, "local-ai/models/a.gguf.part")
        val oldEngine = file(files, "local-ai/engine-b1/llama-server")
        val unknownModel = file(files, "local-ai/models/old.gguf")
        val unknownOk = file(files, "local-ai/models/old.gguf.ok")
        val oldVosk = file(files, "vosk/vosk-model-old/am/final.mdl")
        val rootfsPartial = file(files, "linux/rootfs.partial/etc/x")
        File(files, "linux/rootfs.partial").setLastModified(old)
        val npm = file(files, "linux/rootfs/root/.npm/_cacache/c.bin")
        val deb = file(files, "linux/rootfs/var/cache/apt/archives/x.deb")

        // Debe quedarse.
        val freshCache = file(cache, "new.bin", modified = fresh)
        val freshPartial = file(files, "local-ai/models/b.gguf.part", modified = fresh)
        val activeEngine = file(files, "local-ai/engine-b2/llama-server")
        val activeModel = file(files, "local-ai/models/a.gguf")
        val otherModel = file(files, "local-ai/models/b.gguf")
        val activeVosk = file(files, "vosk/vosk-model-new/am/final.mdl")
        val voskLib = file(files, "vosk/lib/libvosk.so")
        val rootfsFile = file(files, "linux/rootfs/root/project/notes.txt")
        val rootfsTmp = file(files, "linux/rootfs/tmp/work.part")
        val userData = listOf(
            file(files, "reminders/tasks.json"), file(files, "memory/settings.json"),
            file(files, "mods/m/mod.json"), file(files, "generated/img.png"), file(files, "thumbs/a.jpg"),
            file(files, "agent/audit.jsonl"),
        )

        val freed = StorageCleaner.autoClean(layout(files, cache), now) { it.name == "Z4firo.apk" }
        assertTrue(freed > 0)

        listOf(oldCache, staleApk, oldPartial, oldEngine, unknownModel, unknownOk, oldVosk, rootfsPartial, npm, deb)
            .forEach { assertFalse(it.path, it.exists()) }
        (listOf(freshCache, freshPartial, activeEngine, activeModel, otherModel, activeVosk, voskLib, rootfsFile, rootfsTmp) + userData)
            .forEach { assertTrue(it.path, it.exists()) }
    }

    @Test
    fun autoCleanKeepsFreshApkWhenNotStale() {
        val files = tmp.newFolder("files")
        val cache = tmp.newFolder("cache")
        val apk = file(cache, "update/Z4firo.apk", modified = fresh)
        StorageCleaner.autoClean(layout(files, cache), now) { false }
        assertTrue(apk.exists())
    }

    @Test
    fun autoCleanDoesNotFollowLinksInsideRootfs() {
        val files = tmp.newFolder("files")
        val cache = tmp.newFolder("cache")
        val outside = tmp.newFolder("outside")
        val precious = file(outside, "precious.deb")
        File(files, "linux/rootfs/var/cache/apt").mkdirs()
        Files.createSymbolicLink(File(files, "linux/rootfs/var/cache/apt/archives").toPath(), outside.toPath())
        Files.createSymbolicLink(File(files, "linux/rootfs/root").toPath(), outside.toPath())
        StorageCleaner.autoClean(layout(files, cache), now)
        assertTrue(precious.exists())
    }

    @Test
    fun autoCleanIsIdempotent() {
        val files = tmp.newFolder("files")
        val cache = tmp.newFolder("cache")
        file(cache, "old.bin")
        file(files, "local-ai/engine-b1/x")
        file(files, "vosk/vosk-model-old/x")
        file(files, "databases/zafiro.db")
        val first = StorageCleaner.autoClean(layout(files, cache), now)
        val second = StorageCleaner.autoClean(layout(files, cache), now)
        assertTrue(first > 0)
        assertEquals(0L, second)
        assertTrue(File(files, "databases/zafiro.db").exists())
    }

    @Test
    fun autoCleanWithNothingPresentDoesNothing() {
        val files = tmp.newFolder("files")
        val cache = tmp.newFolder("cache")
        assertEquals(0L, StorageCleaner.autoClean(layout(files, cache), now))
    }
}
