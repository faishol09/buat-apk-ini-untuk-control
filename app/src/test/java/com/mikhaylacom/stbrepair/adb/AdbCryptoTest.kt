package com.mikhaylacom.stbrepair.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec

class AdbCryptoTest {

    @Test
    fun signatureVerifiesWithStandardSha1WithRsa() {
        val key = AdbKeyMaterial.generate()
        val token = ByteArray(20) { (it + 1).toByte() }
        val signature = key.signToken(token)
        assertEquals(256, signature.size)

        val publicKey = KeyFactory.getInstance("RSA").generatePublic(
            RSAPublicKeySpec(key.modulus, BigInteger.valueOf(65537)),
        )
        val verifier = Signature.getInstance("SHA1withRSA")
        verifier.initVerify(publicKey)
        verifier.update(token)
        assertTrue(verifier.verify(signature))
    }

    @Test
    fun signatureRejectsModifiedToken() {
        val key = AdbKeyMaterial.generate()
        val token = ByteArray(20) { (it + 1).toByte() }
        val signature = key.signToken(token)
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(
            RSAPublicKeySpec(key.modulus, BigInteger.valueOf(65537)),
        )
        val verifier = Signature.getInstance("SHA1withRSA")
        verifier.initVerify(publicKey)
        verifier.update(token.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() })
        assertTrue(!verifier.verify(signature))
    }

    @Test
    fun androidPublicKeyStructMatchesExpectedLayout() {
        val key = AdbKeyMaterial.generate()
        val struct = key.androidPublicKeyStruct()
        assertEquals(524, struct.size)

        val bb = ByteBuffer.wrap(struct).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(64, bb.getInt(0))
        val n0inv = bb.getInt(4).toLong() and 0xffffffffL
        assertEquals(65537, bb.getInt(520))

        val nLittle = struct.copyOfRange(8, 8 + 256)
        val modulus = BigInteger(1, nLittle.reversedArray())
        assertEquals(key.modulus, modulus)

        val n0 = key.modulus.mod(BigInteger.ONE.shiftLeft(32)).toLong()
        assertEquals(0xffffffffL, (n0 * n0inv) and 0xffffffffL)

        val rrLittle = struct.copyOfRange(264, 264 + 256)
        val rr = BigInteger(1, rrLittle.reversedArray())
        val expectedRr = BigInteger.ONE.shiftLeft(2048 * 2).mod(key.modulus)
        assertEquals(expectedRr, rr)
    }

    @Test
    fun fixedUnsignedEncodingPadsAndTruncatesCorrectly() {
        val value = BigInteger.valueOf(0x010203)
        val encoded = AdbKeyMaterial.toFixedUnsigned(value, 8)
        assertTrue(encoded.contentEquals(byteArrayOf(0, 0, 0, 0, 0, 1, 2, 3)))
        assertEquals(value, BigInteger(1, encoded))
        assertEquals(listOf(1, 2, 3), AdbKeyMaterial.toFixedUnsigned(value, 3).map { it.toInt() and 0xff })
    }

    @Test
    fun shortTokenIsRejected() {
        val key = AdbKeyMaterial.generate()
        var threw = false
        try {
            key.signToken(ByteArray(19))
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
