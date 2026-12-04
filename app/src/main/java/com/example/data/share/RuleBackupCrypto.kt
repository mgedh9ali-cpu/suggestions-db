package com.example.data.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated AES-256-GCM encryption for exported VpnFlow rule backups using PBKDF2-HMAC-SHA256.
 */
object RuleBackupCrypto {
    const val ENCRYPTED_SCHEMA = "vpnflow_encrypted_v1"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    const val MIN_EXPORT_PASSWORD_LENGTH = 12
    private const val ITERATIONS = 100_000
    private const val EXPORT_ITERATIONS = 600_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val prettyJson = Json { prettyPrint = true }

    fun isEncryptedPayload(raw: String): Boolean {
        return runCatching {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{")) return false
            val obj = Json.parseToJsonElement(trimmed).jsonObject
            obj["schema"]?.jsonPrimitive?.contentOrNull == ENCRYPTED_SCHEMA
        }.getOrDefault(false)
    }

    fun encrypt(plainText: String, password: String): Result<String> = runCatching {
        require(password.length >= MIN_EXPORT_PASSWORD_LENGTH) { "Password must be at least 12 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }

        val key = deriveKey(password, salt, EXPORT_ITERATIONS)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val envelope = buildJsonObject {
            put("schema", ENCRYPTED_SCHEMA)
            put("kdf", PBKDF2_ALGORITHM)
            put("iterations", EXPORT_ITERATIONS)
            put("salt", encodeBase64(salt))
            put("iv", encodeBase64(iv))
            put("cipherText", encodeBase64(cipherBytes))
        }
        prettyJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), envelope)
    }

    fun decrypt(encryptedJson: String, password: String): Result<String> = runCatching {
        require(password.isNotEmpty()) { "Password is required." }
        val envelope = Json.parseToJsonElement(encryptedJson.trim()).jsonObject
        require(envelope["schema"]?.jsonPrimitive?.contentOrNull == ENCRYPTED_SCHEMA) {
            "Unsupported encrypted schema."
        }

        val salt = decodeBase64(envelope["salt"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val iv = decodeBase64(envelope["iv"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val cipherBytes = decodeBase64(envelope["cipherText"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val iterations = (envelope["iterations"]?.jsonPrimitive?.intOrNull ?: ITERATIONS)
        require(iterations in 10_000..EXPORT_ITERATIONS) { "Unsupported iteration count." }
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES) { "Invalid salt or IV." }

        val key = deriveKey(password, salt, iterations)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        String(plainBytes, Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        try {
            val rawKey = factory.generateSecret(spec).encoded
            return try {
                SecretKeySpec(rawKey, "AES")
            } finally {
                rawKey.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private const val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    internal fun encodeBase64(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            val remaining = data.size - i

            out.append(BASE64_ALPHABET[(b0 ushr 2) and 0x3F])
            out.append(BASE64_ALPHABET[((b0 shl 4) or (b1 ushr 4)) and 0x3F])
            out.append(if (remaining > 1) BASE64_ALPHABET[((b1 shl 2) or (b2 ushr 6)) and 0x3F] else '=')
            out.append(if (remaining > 2) BASE64_ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    internal fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 == 0) { "Invalid Base64 length" }

        val padding = clean.takeLast(2).count { it == '=' }
        val out = ByteArray((clean.length / 4) * 3 - padding)
        var outIndex = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])

            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outIndex < out.size) out[outIndex++] = ((triple ushr 16) and 0xFF).toByte()
            if (clean[i + 2] != '=' && outIndex < out.size) out[outIndex++] = ((triple ushr 8) and 0xFF).toByte()
            if (clean[i + 3] != '=' && outIndex < out.size) out[outIndex++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(c: Char): Int {
        val idx = BASE64_ALPHABET.indexOf(c)
        require(idx >= 0) { "Invalid Base64 character: $c" }
        return idx
    }
}
