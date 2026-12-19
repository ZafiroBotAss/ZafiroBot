package com.dremarc.zafiro.mods

import com.dremarc.zafiro.i18n.tr
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

enum class TrustLevel {
    OFFICIAL, CATALOG, LOCAL;

    val label: String
        get() = when (this) {
            OFFICIAL -> tr("Oficial")
            CATALOG -> tr("Catálogo")
            LOCAL -> tr("Local sin verificar")
        }
}

object ModTrust {
    const val OFFICIAL_PUBLIC_KEY_HEX = ""

    private val ED25519_X509_PREFIX = hexToBytes("302a300506032b6570032100")
    private val SHA256_HEX = Regex("""^[0-9a-f]{64}$""")

    val officialKey: ByteArray? get() = officialKeyFrom(OFFICIAL_PUBLIC_KEY_HEX)

    fun officialKeyFrom(hex: String): ByteArray? =
        hex.trim().lowercase().takeIf { Regex("^[0-9a-f]{64}$").matches(it) }?.let(::hexToBytes)

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun matchesPin(bytes: ByteArray, pinnedSha256: String?): Boolean {
        val pin = pinnedSha256?.trim()?.lowercase() ?: return false
        if (!SHA256_HEX.matches(pin)) return false
        return MessageDigest.isEqual(sha256Hex(bytes).toByteArray(), pin.toByteArray())
    }

    fun verifyEd25519(publicKey: ByteArray?, message: ByteArray, signature: ByteArray?): Boolean {
        if (publicKey == null || publicKey.size != 32 || signature == null || signature.size != 64) return false
        return runCatching {
            val key = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(ED25519_X509_PREFIX + publicKey))
            Signature.getInstance("Ed25519").run {
                initVerify(key)
                update(message)
                verify(signature)
            }
        }.getOrDefault(false)
    }

    fun evaluate(
        archive: ByteArray,
        manifestBytes: ByteArray,
        signature: ByteArray?,
        pinnedSha256: String? = null,
        publicKey: ByteArray? = officialKey,
    ): TrustLevel = when {
        verifyEd25519(publicKey, manifestBytes, signature) -> TrustLevel.OFFICIAL
        matchesPin(archive, pinnedSha256) -> TrustLevel.CATALOG
        else -> TrustLevel.LOCAL
    }

    fun effective(stored: TrustLevel, publicKey: ByteArray? = officialKey): TrustLevel =
        if (stored == TrustLevel.OFFICIAL && publicKey == null) TrustLevel.LOCAL else stored

    private fun hexToBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { i ->
        hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}
