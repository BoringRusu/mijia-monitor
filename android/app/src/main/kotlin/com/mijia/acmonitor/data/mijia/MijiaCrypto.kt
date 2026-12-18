package com.mijia.acmonitor.data.mijia

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * Cryptographic helpers for Xiaomi / Mijia Cloud API (api.io.mi.com).
 *
 * Uses pure JVM / standard Java APIs (supported on Android API 26+) so protocol tests
 * run identically on JVM unit tests and Android devices.
 */
object MijiaCrypto {

    private val random = SecureRandom()
    private val deviceIdAlphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    /**
     * Generates a pseudo-random uppercase alphanumeric device ID for MiHome headers.
     */
    fun generateDeviceId(length: Int = 16): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(deviceIdAlphabet[random.nextInt(deviceIdAlphabet.length)])
        }
        return sb.toString()
    }

    /**
     * Generates Xiaomi `_nonce`: 8 random bytes + 4-byte big-endian minute timestamp, Base64 encoded.
     */
    fun generateNonce(currentTimeMillis: Long = System.currentTimeMillis()): String {
        val randomBytes = ByteArray(8)
        random.nextBytes(randomBytes)
        val minuteTimestamp = (currentTimeMillis / 60_000L).toInt()
        val buffer = ByteBuffer.allocate(12)
        buffer.put(randomBytes)
        buffer.putInt(minuteTimestamp)
        return Base64.getEncoder().encodeToString(buffer.array())
    }

    /**
     * Computes `signed_nonce = Base64(SHA-256(Base64Decode(ssecurity) + Base64Decode(nonce)))`.
     */
    fun signedNonce(ssecurity: String, nonce: String): String {
        val ssecBytes = Base64.getDecoder().decode(ssecurity.trim())
        val nonceBytes = Base64.getDecoder().decode(nonce.trim())
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(ssecBytes)
        digest.update(nonceBytes)
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    /**
     * RC4-drop1024 implementation required by `api.io.mi.com`.
     */
    class MiRc4(key: ByteArray) {
        private val s = IntArray(256) { it }
        private var i = 0
        private var j = 0

        init {
            require(key.isNotEmpty()) { "RC4 key must not be empty" }
            var k = 0
            for (idx in 0 until 256) {
                k = (k + s[idx] + (key[idx % key.size].toInt() and 0xFF)) and 0xFF
                val tmp = s[idx]
                s[idx] = s[k]
                s[k] = tmp
            }
            // Mijia cloud uses RC4-drop1024: discard the first 1024 keystream bytes.
            drop(1024)
        }

        private fun nextKeystreamByte(): Int {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
            return s[(s[i] + s[j]) and 0xFF]
        }

        private fun drop(count: Int) {
            repeat(count) {
                nextKeystreamByte()
            }
        }

        fun crypt(input: ByteArray): ByteArray {
            val out = ByteArray(input.size)
            for (idx in input.indices) {
                out[idx] = ((input[idx].toInt() and 0xFF) xor nextKeystreamByte()).toByte()
            }
            return out
        }
    }

    fun encryptRc4(signedNonce: String, plaintext: String): String {
        val key = Base64.getDecoder().decode(signedNonce.trim())
        val cipher = MiRc4(key).crypt(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(cipher)
    }

    fun decryptRc4Bytes(signedNonce: String, base64Ciphertext: String): ByteArray {
        val key = Base64.getDecoder().decode(signedNonce.trim())
        val encrypted = Base64.getDecoder().decode(base64Ciphertext.trim())
        return MiRc4(key).crypt(encrypted)
    }

    /**
     * Decrypts a Mijia RC4 response and automatically decompresses GZIP payloads when present.
     */
    fun decryptResponse(signedNonce: String, base64Ciphertext: String): String {
        val raw = decryptRc4Bytes(signedNonce, base64Ciphertext)
        val plainBytes = if (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
        } else {
            raw
        }
        return plainBytes.toString(Charsets.UTF_8)
    }

    /**
     * Computes `Base64(SHA-1("METHOD&/normalized/uri&k1=v1&k2=v2&signed_nonce"))`.
     */
    fun generateEncSignature(
        uri: String,
        method: String,
        signedNonce: String,
        params: Map<String, String>,
    ): String {
        val withoutApp = uri.removePrefix("/app")
        val normalizedUri = if (withoutApp.startsWith("/")) withoutApp else "/$withoutApp"
        val parts = ArrayList<String>(params.size + 3)
        parts.add(method.uppercase())
        parts.add(normalizedUri)
        for ((k, v) in params) {
            parts.add("$k=$v")
        }
        parts.add(signedNonce)
        val joined = parts.joinToString("&")
        val sha1 = MessageDigest.getInstance("SHA-1").digest(joined.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(sha1)
    }

    /**
     * Builds the encrypted POST form parameters (`data`, `rc4_hash__`, `signature`, `ssecurity`, `_nonce`)
     * and returns `signedNonce to formParams`.
     */
    fun buildEncryptedPostParams(
        uri: String,
        ssecurity: String,
        jsonData: String,
        nonce: String = generateNonce(),
    ): Pair<String, Map<String, String>> {
        val signed = signedNonce(ssecurity, nonce)
        val params = linkedMapOf<String, String>()
        params["data"] = jsonData
        params["rc4_hash__"] = generateEncSignature(uri, "POST", signed, params)

        for (key in params.keys.toList()) {
            val value = params.getValue(key)
            params[key] = encryptRc4(signed, value)
        }

        params["signature"] = generateEncSignature(uri, "POST", signed, params)
        params["ssecurity"] = ssecurity
        params["_nonce"] = nonce
        return signed to params
    }

    /**
     * Computes `clientSign = Base64(SHA-1("nonce=<nonce>&<ssecurity>"))` used when exchanging `location`
     * for `serviceToken`.
     */
    fun generateClientSign(nonce: String, ssecurity: String): String {
        val raw = "nonce=$nonce&$ssecurity".toByteArray(Charsets.UTF_8)
        val sha1 = MessageDigest.getInstance("SHA-1").digest(raw)
        return Base64.getEncoder().encodeToString(sha1)
    }
}
