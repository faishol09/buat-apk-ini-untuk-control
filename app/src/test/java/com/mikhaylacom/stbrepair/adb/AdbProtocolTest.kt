package com.mikhaylacom.stbrepair.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AdbProtocolTest {

    @Test
    fun packetRoundTripPreservesHeaderAndPayload() {
        val payload = "host::features=shell_v2;".toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        AdbProtocol.writePacket(out, AdbProtocol.A_CNXN, AdbProtocol.A_VERSION, 4096, payload)

        val message = AdbProtocol.readMessage(ByteArrayInputStream(out.toByteArray()))
        assertEquals(AdbProtocol.A_CNXN, message.command)
        assertEquals(AdbProtocol.A_VERSION, message.arg0)
        assertEquals(4096, message.arg1)
        assertArrayEquals(payload, message.payload)
        assertEquals("host::features=shell_v2;", message.text)
    }

    @Test
    fun emptyPayloadPacketRoundTrip() {
        val out = ByteArrayOutputStream()
        AdbProtocol.writePacket(out, AdbProtocol.A_OKAY, 1, 2, AdbProtocol.EMPTY)
        val message = AdbProtocol.readMessage(ByteArrayInputStream(out.toByteArray()))
        assertEquals(AdbProtocol.A_OKAY, message.command)
        assertEquals(1, message.arg0)
        assertEquals(2, message.arg1)
        assertEquals(0, message.payload.size)
    }

    @Test
    fun fragmentedStreamIsReassembled() {
        val payload = ByteArray(512) { (it % 251).toByte() }
        val raw = AdbProtocol.packet(AdbProtocol.A_WRTE, 3, 4, payload)
        val input = object : java.io.InputStream() {
            private var pos = 0
            override fun read(): Int = if (pos < raw.size) raw[pos++].toInt() and 0xff else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= raw.size) return -1
                val chunk = minOf(7, minOf(len, raw.size - pos))
                System.arraycopy(raw, pos, b, off, chunk)
                pos += chunk
                return chunk
            }
        }
        val message = AdbProtocol.readMessage(input)
        assertEquals(AdbProtocol.A_WRTE, message.command)
        assertArrayEquals(payload, message.payload)
    }

    @Test
    fun corruptMagicIsRejected() {
        val raw = AdbProtocol.packet(AdbProtocol.A_OPEN, 0, 0, "exec:id".toByteArray())
        raw[20] = (raw[20].toInt() xor 0xff).toByte()
        assertThrows(AdbProtocolException::class.java) {
            AdbProtocol.readMessage(ByteArrayInputStream(raw))
        }
    }

    @Test
    fun corruptChecksumIsRejected() {
        val payload = "shell:id".toByteArray()
        val raw = AdbProtocol.packet(AdbProtocol.A_WRTE, 1, 2, payload)
        raw[24] = (raw[24].toInt() xor 0xff).toByte()
        assertThrows(AdbProtocolException::class.java) {
            AdbProtocol.readMessage(ByteArrayInputStream(raw))
        }
    }

    @Test
    fun truncatedStreamRaisesEof() {
        val raw = AdbProtocol.packet(AdbProtocol.A_WRTE, 1, 2, ByteArray(100))
        assertThrows(EOFException::class.java) {
            AdbProtocol.readMessage(ByteArrayInputStream(raw.copyOf(40)))
        }
    }

    @Test
    fun oversizedPayloadIsRejected() {
        val header = ByteBuffer.allocate(AdbProtocol.HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(AdbProtocol.A_WRTE)
            .putInt(0)
            .putInt(0)
            .putInt(8 * 1024 * 1024)
            .putInt(0)
            .putInt(AdbProtocol.A_WRTE.inv())
            .array()
        assertThrows(AdbProtocolException::class.java) {
            AdbProtocol.readMessage(ByteArrayInputStream(header))
        }
    }

    @Test
    fun commandNamesMapToProtocolTokens() {
        assertEquals("CNXN", AdbProtocol.commandName(AdbProtocol.A_CNXN))
        assertEquals("AUTH", AdbProtocol.commandName(AdbProtocol.A_AUTH))
        assertEquals("OPEN", AdbProtocol.commandName(AdbProtocol.A_OPEN))
        assertEquals("OKAY", AdbProtocol.commandName(AdbProtocol.A_OKAY))
        assertEquals("CLSE", AdbProtocol.commandName(AdbProtocol.A_CLSE))
        assertEquals("WRTE", AdbProtocol.commandName(AdbProtocol.A_WRTE))
        assertEquals("STLS", AdbProtocol.commandName(AdbProtocol.A_STLS))
        assertEquals("0xcafe", AdbProtocol.commandName(0xcafe))
    }
}
