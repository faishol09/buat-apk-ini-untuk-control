package com.mikhaylacom.stbrepair.adb

import android.content.Context
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.RSAPrivateCrtKey

/**
 * ADB host authentication material. The private key is stored only in the
 * app-private preferences file and is never written to logs or reports.
 */
class AdbKeyMaterial(
    val modulus: BigInteger,
    val privateExponent: BigInteger,
    val comment: String = "mikhaylacom@android",
) {
    private val keyBytes: Int = (modulus.bitLength() + 7) / 8

    fun signToken(token: ByteArray): ByteArray {
        require(token.size == 20) { "Token ADB harus 20 byte" }
        val digest = MessageDigest.getInstance("SHA-1").digest(token)
        val digestInfo = SHA1_DIGEST_INFO_PREFIX + digest
        val paddingLength = keyBytes - digestInfo.size - 3
        require(paddingLength >= 8) { "Kunci RSA terlalu pendek" }
        val block = ByteArray(keyBytes)
        block[0] = 0x00
        block[1] = 0x01
        for (i in 0 until paddingLength) block[2 + i] = 0xff.toByte()
        block[2 + paddingLength] = 0x00
        System.arraycopy(digestInfo, 0, block, 3 + paddingLength, digestInfo.size)
        val signed = BigInteger(1, block).modPow(privateExponent, modulus)
        return toFixedUnsigned(signed, keyBytes)
    }

    /**
     * Android's RSAPublicKey struct:
     * uint32 modulus_size_words, uint32 n0inv, modulus[64] (little endian),
     * rr[64] (little endian), uint32 exponent.
     */
    fun androidPublicKeyStruct(): ByteArray {
        require(keyBytes == 256) { "ADB membutuhkan kunci RSA 2048-bit" }
        val n = toFixedUnsigned(modulus, 256)
        val nLittle = n.reversedArray()
        val r = BigInteger.ONE.shiftLeft(2048 * 2).mod(modulus)
        val rrLittle = toFixedUnsigned(r, 256).reversedArray()
        val n0 = modulus.mod(BigInteger.ONE.shiftLeft(32)).toLong()
        var inv = 1L
        repeat(6) {
            inv = (inv * (2L - n0 * inv)) and 0xffffffffL
        }
        val n0inv = (-inv) and 0xffffffffL
        val out = ByteArray(4 + 4 + 256 + 256 + 4)
        putIntLe(out, 0, 64)
        putIntLe(out, 4, n0inv.toInt())
        System.arraycopy(nLittle, 0, out, 8, 256)
        System.arraycopy(rrLittle, 0, out, 264, 256)
        putIntLe(out, 520, 65537)
        return out
    }

    fun adbPublicKeyPayload(): ByteArray {
        val encoded = Base64.encode(androidPublicKeyStruct())
        return (encoded + " " + comment + "\u0000").toByteArray(Charsets.UTF_8)
    }

    companion object {
        private val SHA1_DIGEST_INFO_PREFIX = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )

        fun generate(): AdbKeyMaterial {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048)
            val pair = generator.generateKeyPair()
            val privateKey = pair.private as RSAPrivateCrtKey
            return AdbKeyMaterial(privateKey.modulus, privateKey.privateExponent)
        }

        fun fromBase64(modulus: String, privateExponent: String): AdbKeyMaterial? {
            return try {
                val m = BigInteger(1, Base64.decode(modulus))
                val d = BigInteger(1, Base64.decode(privateExponent))
                if (m.bitLength() < 2048 || d.signum() <= 0) null
                else AdbKeyMaterial(m, d)
            } catch (_: Exception) {
                null
            }
        }

        fun toFixedUnsigned(value: BigInteger, length: Int): ByteArray {
            val raw = value.toByteArray()
            val out = ByteArray(length)
            val srcStart = if (raw.size > length) raw.size - length else 0
            val dstStart = if (raw.size < length) length - raw.size else 0
            val count = minOf(raw.size, length)
            System.arraycopy(raw, srcStart, out, dstStart, count)
            return out
        }

        private fun putIntLe(target: ByteArray, offset: Int, value: Int) {
            target[offset] = (value and 0xff).toByte()
            target[offset + 1] = ((value ushr 8) and 0xff).toByte()
            target[offset + 2] = ((value ushr 16) and 0xff).toByte()
            target[offset + 3] = ((value ushr 24) and 0xff).toByte()
        }
    }
}

class AdbKeyStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("adb_host_key", Context.MODE_PRIVATE)

    fun getOrCreate(): AdbKeyMaterial {
        val existing = prefs.getString(KEY_MODULUS, null)
        val exponent = prefs.getString(KEY_PRIVATE_EXPONENT, null)
        if (existing != null && exponent != null) {
            AdbKeyMaterial.fromBase64(existing, exponent)?.let { return it }
        }
        val generated = AdbKeyMaterial.generate()
        prefs.edit()
            .putString(KEY_MODULUS, Base64.encode(AdbKeyMaterial.toFixedUnsigned(generated.modulus, 256)))
            .putString(KEY_PRIVATE_EXPONENT, Base64.encode(AdbKeyMaterial.toFixedUnsigned(generated.privateExponent, 256)))
            .apply()
        return generated
    }

    private companion object {
        const val KEY_MODULUS = "modulus"
        const val KEY_PRIVATE_EXPONENT = "private_exponent"
    }
}

object Base64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(ALPHABET[(triple ushr 18) and 0x3f])
            sb.append(ALPHABET[(triple ushr 12) and 0x3f])
            sb.append(if (i + 1 < data.size) ALPHABET[(triple ushr 6) and 0x3f] else '=')
            sb.append(if (i + 2 < data.size) ALPHABET[triple and 0x3f] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun decode(text: String): ByteArray {
        val clean = text.filterNot { it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < clean.length) {
            val c0 = indexOf(clean[i])
            val c1 = if (i + 1 < clean.length) indexOf(clean[i + 1]) else -1
            val c2 = if (i + 2 < clean.length && clean[i + 2] != '=') indexOf(clean[i + 2]) else -1
            val c3 = if (i + 3 < clean.length && clean[i + 3] != '=') indexOf(clean[i + 3]) else -1
            if (c0 < 0 || c1 < 0) throw IllegalArgumentException("Base64 tidak valid")
            val triple = (c0 shl 18) or (c1 shl 12) or ((if (c2 < 0) 0 else c2) shl 6) or (if (c3 < 0) 0 else c3)
            out.write((triple ushr 16) and 0xff)
            if (c2 >= 0) out.write((triple ushr 8) and 0xff)
            if (c3 >= 0) out.write(triple and 0xff)
            i += 4
        }
        return out.toByteArray()
    }

    private fun indexOf(c: Char): Int = when (c) {
        in 'A'..'Z' -> c - 'A'
        in 'a'..'z' -> c - 'a' + 26
        in '0'..'9' -> c - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }
}
