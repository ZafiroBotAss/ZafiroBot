package com.dremarc.zafiro.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class ModTrustTest {

    private val archive = "zip".toByteArray()
    private val manifest = "{}".toByteArray()

    @Test
    fun sha256Pin() {
        val sha = ModTrust.sha256Hex(archive)
        assertEquals(64, sha.length)
        assertTrue(ModTrust.matchesPin(archive, sha.uppercase()))
        assertFalse(ModTrust.matchesPin(archive, "0".repeat(64)))
        assertFalse(ModTrust.matchesPin(archive, null))
        assertEquals(TrustLevel.CATALOG, ModTrust.evaluate(archive, manifest, null, sha, publicKey = null))
        assertEquals(TrustLevel.LOCAL, ModTrust.evaluate(archive, manifest, null, null, publicKey = null))
    }

    @Test
    fun officialNeverGrantedWithoutKey() {
        assertNull(ModTrust.officialKeyFrom(ModTrust.OFFICIAL_PUBLIC_KEY_HEX))
        assertEquals(TrustLevel.LOCAL, ModTrust.effective(TrustLevel.OFFICIAL, publicKey = null))
        assertEquals(TrustLevel.LOCAL, ModTrust.evaluate(archive, manifest, ByteArray(64), null))
    }

    @Test
    fun verifiesEd25519Signature() {
        val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val raw = pair.public.encoded.takeLast(32).toByteArray()
        val signature = Signature.getInstance("Ed25519").run {
            initSign(pair.private)
            update(manifest)
            sign()
        }
        assertTrue(ModTrust.verifyEd25519(raw, manifest, signature))
        assertFalse(ModTrust.verifyEd25519(raw, "{ }".toByteArray(), signature))
        assertEquals(TrustLevel.OFFICIAL, ModTrust.evaluate(archive, manifest, signature, null, publicKey = raw))
    }
}
