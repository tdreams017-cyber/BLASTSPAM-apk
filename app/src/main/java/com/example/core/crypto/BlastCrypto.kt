package com.example.core.crypto

import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class ParsedInviteLink(
    val roomId: String,
    val keyBase64: String,
)

object BlastCrypto {
    private const val AES_KEY_BYTES = 32
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    fun generateRoomToken(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateRoomKeyBase64(): String {
        val bytes = ByteArray(AES_KEY_BYTES)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateEphemeralNonce(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateEditSecret(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encryptAesGcm(plaintext: ByteArray, keyBase64: String): String {
        val keyBytes = decodeBase64Url(keyBase64)
        require(keyBytes.size == AES_KEY_BYTES) { "Invalid AES-256 key length" }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptAesGcm(encoded: String, keyBase64: String): ByteArray {
        val keyBytes = decodeBase64Url(keyBase64)
        require(keyBytes.size == AES_KEY_BYTES) { "Invalid AES-256 key length" }
        val combined = Base64.decode(encoded, Base64.DEFAULT)
        require(combined.size > GCM_IV_BYTES + 16) { "Ciphertext too short" }
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun buildInviteUri(roomId: String, keyBase64: String): String {
        return "blastspam://join/$roomId#$keyBase64"
    }

    fun buildShareableWebUri(roomId: String, keyBase64: String): String {
        return "https://blastspam.app/join/$roomId#$keyBase64"
    }

    fun parseInviteLink(raw: String): ParsedInviteLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val roomId = when {
            uri.scheme == "blastspam" && uri.host == "join" -> uri.pathSegments.firstOrNull()
            uri.scheme == "https" && uri.host == "blastspam.app" && uri.pathSegments.firstOrNull() == "join" ->
                uri.pathSegments.getOrNull(1)
            else -> null
        } ?: return null

        val key = uri.fragment?.trim().orEmpty()
        if (roomId.length < 12 || key.isEmpty()) return null
        val decoded = runCatching { decodeBase64Url(key) }.getOrNull() ?: return null
        if (decoded.size != AES_KEY_BYTES) return null
        return ParsedInviteLink(roomId = roomId, keyBase64 = key)
    }

    private fun decodeBase64Url(input: String): ByteArray {
        val normalized = input.replace('-', '+').replace('_', '/')
        return Base64.decode(normalized, Base64.DEFAULT)
    }
}
