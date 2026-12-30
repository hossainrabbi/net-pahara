package com.shieldnet.firewall.data.preferences

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object PinHasher {

    private const val SALT_BYTE_LENGTH = 16
    private val secureRandom = SecureRandom()

    fun generateSaltBase64(): String {
        val salt = ByteArray(SALT_BYTE_LENGTH)
        secureRandom.nextBytes(salt)
        return Base64.getEncoder().encodeToString(salt)
    }

    fun hashPinSha256(pin: String, saltBase64: String): String {
        val saltBytes = Base64.getDecoder().decode(saltBase64)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(saltBytes)
        val hashed = digest.digest(pin.toByteArray(StandardCharsets.UTF_8))
        return Base64.getEncoder().encodeToString(hashed)
    }

    fun verifyPin(candidatePin: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (!isValidPinFormat(candidatePin)) return false
        return try {
            val candidateHash = hashPinSha256(candidatePin, saltBase64)
            MessageDigest.isEqual(
                candidateHash.toByteArray(StandardCharsets.UTF_8),
                expectedHashBase64.toByteArray(StandardCharsets.UTF_8)
            )
        } catch (_: Exception) {
            false
        }
    }

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }
}
