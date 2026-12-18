package com.mikhaylacom.stbrepair.adb

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

data class AdbMessage(
    val command: Int,
    val arg0: Int,
    val arg1: Int,
    val payload: ByteArray,
) {
    val text: String
        get() = payload.toString(Charsets.UTF_8)
}

object AdbProtocol {
    const val A_CNXN = 0x4e584e43
    const val A_AUTH = 0x48545541
    const val A_OPEN = 0x4e45504f
    const val A_OKAY = 0x59414b4f
    const val A_CLSE = 0x45534c43
    const val A_WRTE = 0x45545257
    const val A_STLS = 0x534c5453

    const val A_VERSION = 0x01000000
    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_RSAPUBLICKEY = 3

    const val MAX_DATA = 256 * 1024
    const val HEADER_SIZE = 24
    private const val MAX_PAYLOAD = 4 * 1024 * 1024

    val EMPTY = ByteArray(0)

    fun header(command: Int, arg0: Int, arg1: Int, payload: ByteArray): ByteArray {
        val crc = CRC32().apply { update(payload) }.value
        return ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command)
            .putInt(arg0)
            .putInt(arg1)
            .putInt(payload.size)
            .putInt(crc.toInt())
            .putInt(command.inv())
            .array()
    }

    fun packet(command: Int, arg0: Int, arg1: Int, payload: ByteArray): ByteArray {
        val h = header(command, arg0, arg1, payload)
        val out = ByteArray(h.size + payload.size)
        System.arraycopy(h, 0, out, 0, h.size)
        System.arraycopy(payload, 0, out, h.size, payload.size)
        return out
    }

    fun writePacket(out: OutputStream, command: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        out.write(header(command, arg0, arg1, payload))
        if (payload.isNotEmpty()) out.write(payload)
        out.flush()
    }

    fun readMessage(input: InputStream): AdbMessage {
        val header = ByteArray(HEADER_SIZE)
        readFully(input, header)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = bb.int
        val arg0 = bb.int
        val arg1 = bb.int
        val length = bb.int
        val crc = bb.int
        val magic = bb.int
        if (magic != command.inv()) {
            throw AdbProtocolException("Header ADB tidak valid (magic tidak cocok)")
        }
        if (length < 0 || length > MAX_PAYLOAD) {
            throw AdbProtocolException("Panjang payload ADB tidak valid: $length")
        }
        val payload = ByteArray(length)
        if (length > 0) readFully(input, payload)
        if (length > 0) {
            val actual = CRC32().apply { update(payload) }.value.toInt()
            if (crc != 0 && crc != actual) {
                throw AdbProtocolException("Checksum payload ADB tidak cocok")
            }
        }
        return AdbMessage(command, arg0, arg1, payload)
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = try {
                input.read(buffer, offset, buffer.size - offset)
            } catch (e: IOException) {
                throw e
            }
            if (read < 0) throw EOFException("Koneksi ADB ditutup oleh perangkat")
            if (read == 0) continue
            offset += read
        }
    }

    fun commandName(command: Int): String = when (command) {
        A_CNXN -> "CNXN"
        A_AUTH -> "AUTH"
        A_OPEN -> "OPEN"
        A_OKAY -> "OKAY"
        A_CLSE -> "CLSE"
        A_WRTE -> "WRTE"
        A_STLS -> "STLS"
        else -> "0x${command.toUInt().toString(16)}"
    }
}
