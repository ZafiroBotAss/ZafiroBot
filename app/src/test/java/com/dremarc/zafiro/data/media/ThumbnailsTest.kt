package com.dremarc.zafiro.data.media

import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.AttachmentKind
import com.dremarc.zafiro.domain.model.toInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThumbnailsTest {

    @Test
    fun keyIsDeterministicAndValid() {
        val a = ThumbLogic.keyFor("abc")
        assertEquals(a, ThumbLogic.keyFor("abc"))
        assertNotEquals(a, ThumbLogic.keyFor("abd"))
        assertEquals(32, a.length)
        assertTrue(ThumbLogic.isValidKey(a))
    }

    @Test
    fun rejectsUnsafeKeys() {
        assertFalse(ThumbLogic.isValidKey(null))
        assertFalse(ThumbLogic.isValidKey("../../etc/passwd"))
        assertFalse(ThumbLogic.isValidKey("ABCDEF0123456789ABCDEF0123456789"))
        assertFalse(ThumbLogic.isValidKey("abc"))
    }

    @Test
    fun fileNameRoundTrip() {
        val k = ThumbLogic.keyFor("x")
        assertEquals(k, ThumbLogic.keyOfFileName(ThumbLogic.fileName(k)))
        assertNull(ThumbLogic.keyOfFileName("$k.tmp"))
        assertNull(ThumbLogic.keyOfFileName("foo.jpg"))
    }

    @Test
    fun targetSizeKeepsAspectAndNeverUpscales() {
        assertEquals(256 to 192, ThumbLogic.targetSize(1568, 1176))
        assertEquals(144 to 256, ThumbLogic.targetSize(900, 1600))
        assertEquals(100 to 50, ThumbLogic.targetSize(100, 50))
        assertEquals(1 to 1, ThumbLogic.targetSize(0, 10))
        assertEquals(256 to 1, ThumbLogic.targetSize(5000, 3))
    }

    @Test
    fun sampleSizeIsPowerOfTwoKeepingTarget() {
        assertEquals(1, ThumbLogic.sampleSize(256, 200, 256))
        assertEquals(4, ThumbLogic.sampleSize(1568, 1000, 256))
        assertEquals(1, ThumbLogic.sampleSize(500, 400, 256))
        assertEquals(1, ThumbLogic.sampleSize(0, 0, 256))
    }

    @Test
    fun fallbackDecision() {
        val k = ThumbLogic.keyFor("x")
        assertEquals(ThumbLogic.Show.THUMBNAIL, ThumbLogic.decide(true, k, true))
        assertEquals(ThumbLogic.Show.ICON_CARD, ThumbLogic.decide(true, k, false))
        assertEquals(ThumbLogic.Show.ICON_CARD, ThumbLogic.decide(true, null, true))
        assertEquals(ThumbLogic.Show.ICON_CARD, ThumbLogic.decide(false, k, true))
        assertEquals(ThumbLogic.Show.ICON_CARD, ThumbLogic.decide(true, "../x", true))
    }

    @Test
    fun orphansRespectReferencesAndGrace() {
        val keep = ThumbLogic.keyFor("keep")
        val old = ThumbLogic.keyFor("old")
        val fresh = ThumbLogic.keyFor("fresh")
        val now = 10L * ThumbLogic.GRACE_MS
        val entries = listOf(
            ThumbLogic.Entry(ThumbLogic.fileName(keep), 0),
            ThumbLogic.Entry(ThumbLogic.fileName(old), 0),
            ThumbLogic.Entry(ThumbLogic.fileName(fresh), now - 1000),
            ThumbLogic.Entry("$old.tmp", 0),
        )
        assertEquals(
            listOf(ThumbLogic.fileName(old), "$old.tmp"),
            ThumbLogic.orphans(entries, setOf(keep), now),
        )
    }

    @Test
    fun toInfoCarriesKeyOnlyForImages() {
        val img = Attachment.Image("a.jpg", "image/jpeg", "QUJD").toInfo()
        assertEquals(AttachmentKind.IMAGE, img.kind)
        assertEquals(ThumbLogic.keyFor("QUJD"), img.thumbKey)
        assertNull(Attachment.Pdf("a.pdf", "QUJD").toInfo().thumbKey)
        assertNull(Attachment.Text("a.txt", "hi").toInfo().thumbKey)
    }

    @Test
    fun storeEnsureIsIdempotentAndSweeps() {
        val dir = java.nio.file.Files.createTempDirectory("thumbs").toFile().resolve("t")
        var calls = 0
        val store = ThumbnailStore(dir, ThumbCodec { calls++; byteArrayOf(1, 2, 3) })
        val key = ThumbLogic.keyFor("img")
        assertFalse(store.exists(key))
        val f = store.ensure(key, "img")
        assertTrue(f!!.isFile)
        store.ensure(key, "img")
        assertEquals(1, calls)
        assertTrue(store.exists(key))
        assertNull(store.ensure("bad/key", "img"))
        // referenced and recent: kept; unreferenced but recent: kept by grace
        assertEquals(0, store.sweep(setOf(key)))
        f.setLastModified(0)
        assertEquals(0, store.sweep(setOf(key)))
        assertEquals(1, store.sweep(emptySet()))
        assertFalse(store.exists(key))
        store.ensure(key, "img")
        store.delete(listOf(key))
        assertFalse(File(dir, ThumbLogic.fileName(key)).exists())
    }

    @Test
    fun codecFailureLeavesNoFile() {
        val dir = java.nio.file.Files.createTempDirectory("thumbs2").toFile()
        val store = ThumbnailStore(dir, ThumbCodec { null })
        assertNull(store.ensure(ThumbLogic.keyFor("z"), "z"))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }
}
