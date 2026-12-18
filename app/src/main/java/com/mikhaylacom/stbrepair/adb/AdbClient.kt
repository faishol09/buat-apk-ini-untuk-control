package com.mikhaylacom.stbrepair.adb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Minimal ADB host client over TCP/IP. It speaks the transport protocol directly
 * (no adb binary or adb server needed on the phone) and supports RSA AUTH,
 * shell v1, shell v2 and raw exec streams.
 */
class AdbClient(
    private val keyProvider: () -> AdbKeyMaterial,
    private val onAuthStage: (AdbAuthStage) -> Unit = {},
) : Closeable {

    private val mutex = Mutex()

    @Volatile
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null
    private var maxData: Int = AdbProtocol.MAX_DATA
    private var nextId: Int = 1

    @Volatile
    var deviceBanner: String = ""
        private set

    @Volatile
    var deviceFeatures: Set<String> = emptySet()
        private set

    val isConnected: Boolean
        get() = socket?.let { !it.isClosed && it.isConnected } == true

    suspend fun connect(
        host: String,
        port: Int,
        connectTimeoutMs: Int = 8_000,
        authTimeoutMs: Int = 35_000,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeSocketInternal()
            onAuthStage(AdbAuthStage.CONNECTING)
            val s = Socket()
            try {
                s.tcpNoDelay = true
                s.keepAlive = true
                s.connect(InetSocketAddress(host, port), connectTimeoutMs)
                s.soTimeout = 10_000
                val inp = BufferedInputStream(s.getInputStream())
                val out = BufferedOutputStream(s.getOutputStream())

                val banner = "host::features=shell_v2,cmd,stat_v2,ls_v2;\u0000"
                AdbProtocol.writePacket(
                    out,
                    AdbProtocol.A_CNXN,
                    AdbProtocol.A_VERSION,
                    AdbProtocol.MAX_DATA,
                    banner.toByteArray(Charsets.UTF_8),
                )

                val key = keyProvider()
                var signatureSent = false
                var publicKeySent = false
                var publicKeyAttempts = 0
                val deadline = System.currentTimeMillis() + authTimeoutMs

                while (true) {
                    val remaining = deadline - System.currentTimeMillis()
                    if (remaining <= 0) {
                        throw if (publicKeySent) {
                            AdbAuthenticationException(
                                "Otorisasi ADB belum disetujui di STB. Pilih Izinkan pada dialog debugging STB, lalu coba lagi."
                            )
                        } else {
                            AdbTimeoutException("Waktu koneksi ke STB habis. Periksa IP, port, dan jaringan lokal.")
                        }
                    }
                    s.soTimeout = remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(500)
                    val message = try {
                        AdbProtocol.readMessage(inp)
                    } catch (e: SocketTimeoutException) {
                        throw if (publicKeySent) {
                            AdbAuthenticationException(
                                "Otorisasi ADB belum disetujui di STB. Pilih Izinkan pada dialog debugging STB, lalu coba lagi.",
                                e,
                            )
                        } else {
                            AdbTimeoutException("STB tidak merespons handshake ADB.", e)
                        }
                    } catch (e: EOFException) {
                        throw AdbConnectionException("STB menutup koneksi ADB sebelum terhubung.", e)
                    }

                    when (message.command) {
                        AdbProtocol.A_CNXN -> {
                            deviceBanner = message.text.trimEnd('\u0000')
                            deviceFeatures = parseFeatures(deviceBanner)
                            maxData = message.arg1.coerceIn(4096, AdbProtocol.MAX_DATA)
                            socket = s
                            input = inp
                            output = out
                            nextId = 1
                            s.soTimeout = 0
                            onAuthStage(AdbAuthStage.CONNECTED)
                            return@withLock
                        }

                        AdbProtocol.A_AUTH -> {
                            if (message.arg0 != AdbProtocol.AUTH_TOKEN) {
                                throw AdbProtocolException("Jenis permintaan autentikasi ADB tidak dikenal: ${message.arg0}")
                            }
                            if (message.payload.size != 20) {
                                throw AdbProtocolException("Token autentikasi ADB tidak valid")
                            }
                            if (!signatureSent) {
                                onAuthStage(AdbAuthStage.SIGNING)
                                val signature = key.signToken(message.payload)
                                AdbProtocol.writePacket(out, AdbProtocol.A_AUTH, AdbProtocol.AUTH_SIGNATURE, 0, signature)
                                signatureSent = true
                            } else {
                                if (publicKeyAttempts >= 3) {
                                    throw AdbAuthenticationException(
                                        "STB menolak kunci ADB. Hapus kunci debugging lama di STB atau aktifkan ulang ADB jaringan."
                                    )
                                }
                                onAuthStage(AdbAuthStage.WAITING_FOR_APPROVAL)
                                AdbProtocol.writePacket(
                                    out,
                                    AdbProtocol.A_AUTH,
                                    AdbProtocol.AUTH_RSAPUBLICKEY,
                                    0,
                                    key.adbPublicKeyPayload(),
                                )
                                publicKeySent = true
                                publicKeyAttempts++
                            }
                        }

                        AdbProtocol.A_CLSE -> throw AdbAuthenticationException(
                            "STB menolak koneksi ADB. Pastikan autentikasi debugging diizinkan."
                        )

                        AdbProtocol.A_STLS -> throw AdbProtocolException(
                            "STB meminta koneksi TLS yang belum didukung aplikasi ini."
                        )

                        else -> throw AdbProtocolException(
                            "Pesan ADB tidak terduga saat handshake: ${AdbProtocol.commandName(message.command)}"
                        )
                    }
                }
            } catch (e: AdbException) {
                closeQuietly(s)
                onAuthStage(AdbAuthStage.CONNECTING)
                throw e
            } catch (e: SocketTimeoutException) {
                closeQuietly(s)
                onAuthStage(AdbAuthStage.CONNECTING)
                throw AdbTimeoutException("Koneksi ke STB timeout. Pastikan HP dan STB berada di jaringan lokal yang sama.", e)
            } catch (e: ConnectException) {
                closeQuietly(s)
                onAuthStage(AdbAuthStage.CONNECTING)
                throw AdbConnectionException("Koneksi ditolak STB. Pastikan ADB jaringan aktif di port yang benar.", e)
            } catch (e: NoRouteToHostException) {
                closeQuietly(s)
                onAuthStage(AdbAuthStage.CONNECTING)
                throw AdbConnectionException("STB tidak dapat dijangkau. Periksa alamat IP dan jaringan lokal.", e)
            } catch (e: IOException) {
                closeQuietly(s)
                onAuthStage(AdbAuthStage.CONNECTING)
                throw AdbConnectionException("Gagal terhubung ke STB: ${e.message ?: "gangguan jaringan"}", e)
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeSocketInternal()
        }
    }

    override fun close() {
        closeSocketInternal()
    }

    suspend fun execute(
        command: String,
        timeoutMs: Int = 15_000,
        maxOutputBytes: Int = 4 * 1024 * 1024,
    ): AdbShellResult = withContext(Dispatchers.IO) {
        require(!command.contains('\u0000')) { "Perintah tidak valid" }
        mutex.withLock {
            ensureConnected()
            val s = socket!!
            s.soTimeout = timeoutMs
            try {
                if (deviceFeatures.contains("shell_v2")) {
                    executeShellV2(command, maxOutputBytes)
                } else {
                    executeShellV1(command, maxOutputBytes)
                }
            } catch (e: SocketTimeoutException) {
                closeSocketInternal()
                throw AdbTimeoutException("Perintah ke STB melebihi batas waktu.", e)
            } catch (e: AdbException) {
                throw e
            } catch (e: IOException) {
                closeSocketInternal()
                throw AdbConnectionException("Koneksi ADB terputus: ${e.message ?: "gangguan jaringan"}", e)
            } finally {
                if (isConnected) runCatching { s.soTimeout = 0 }
            }
        }
    }

    /**
     * Streams the output of a raw exec service (binary-safe) to [block].
     * The mutex is held for the whole stream so no other command can interleave.
     */
    suspend fun <T> readService(
        service: String,
        timeoutMs: Int = 60_000,
        block: (InputStream) -> T,
    ): T = withContext(Dispatchers.IO) {
        require(!service.contains('\u0000')) { "Layanan tidak valid" }
        mutex.withLock {
            ensureConnected()
            val s = socket!!
            s.soTimeout = timeoutMs
            try {
                val localId = allocateId()
                val remoteId = openService(service, localId)
                val stream = RawInputStream(localId, remoteId)
                try {
                    block(stream)
                } finally {
                    stream.closeGracefully()
                }
            } catch (e: SocketTimeoutException) {
                closeSocketInternal()
                throw AdbTimeoutException("Streaming dari STB timeout.", e)
            } catch (e: AdbException) {
                throw e
            } catch (e: IOException) {
                closeSocketInternal()
                throw AdbConnectionException("Koneksi ADB terputus saat streaming: ${e.message ?: "gangguan jaringan"}", e)
            } finally {
                if (isConnected) runCatching { s.soTimeout = 0 }
            }
        }
    }

    /**
     * Runs a shell v2 command and streams [inputStream] to its stdin. Used for
     * restoring a partition image through dd. Requires shell_v2 for an explicit
     * stdin close and exit code.
     */
    suspend fun writeCommandWithInput(
        command: String,
        inputStream: InputStream,
        totalBytes: Long,
        timeoutMs: Int = 120_000,
        onProgress: (Long) -> Unit = {},
    ): AdbShellResult = withContext(Dispatchers.IO) {
        require(!command.contains('\u0000')) { "Perintah tidak valid" }
        mutex.withLock {
            ensureConnected()
            if (!deviceFeatures.contains("shell_v2")) {
                throw AdbProtocolException(
                    "STB tidak mendukung shell_v2. Restore aman tidak dapat dijalankan pada perangkat ini."
                )
            }
            val s = socket!!
            s.soTimeout = timeoutMs
            try {
                val localId = allocateId()
                val remoteId = openService("shell,v2,TERM=xterm-256color,raw:$command", localId)
                val session = ShellV2Session(localId, remoteId, 4 * 1024 * 1024)
                val chunkSize = (maxData - SHELL_HEADER_SIZE).coerceAtLeast(1024)
                val buffer = ByteArray(chunkSize)
                var sent = 0L
                while (!session.closed) {
                    val read = inputStream.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    session.send(shellFrame(SHELL_ID_STDIN, buffer, read))
                    sent += read
                    onProgress(sent)
                }
                if (!session.closed) {
                    session.send(shellFrame(SHELL_ID_CLOSE_STDIN, ByteArray(0), 0))
                }
                val result = if (session.closed) session.result() else session.readUntilClosed()
                if (result.exitCode == null) {
                    throw AdbStreamException(
                        "Perintah selesai tanpa kode keluar. ${result.stderr.ifBlank { "Koneksi mungkin terputus." }}"
                    )
                }
                if (totalBytes > 0 && sent < totalBytes && result.exitCode == 0) {
                    throw AdbStreamException("Data yang terkirim tidak lengkap ($sent dari $totalBytes byte).")
                }
                result
            } catch (e: SocketTimeoutException) {
                closeSocketInternal()
                throw AdbTimeoutException("Operasi tulis ke STB timeout.", e)
            } catch (e: AdbException) {
                throw e
            } catch (e: IOException) {
                closeSocketInternal()
                throw AdbConnectionException("Koneksi ADB terputus saat menulis: ${e.message ?: "gangguan jaringan"}", e)
            } finally {
                if (isConnected) runCatching { s.soTimeout = 0 }
            }
        }
    }

    private fun ensureConnected() {
        if (!isConnected || input == null || output == null) {
            throw AdbConnectionException("Belum terhubung ke STB.")
        }
    }

    private fun allocateId(): Int {
        var id = nextId
        nextId++
        if (nextId <= 0) nextId = 1
        if (id == 0) {
            id = 1
            nextId = 2
        }
        return id
    }

    private fun openService(service: String, localId: Int): Int {
        val out = output ?: throw AdbConnectionException("Belum terhubung ke STB.")
        val inp = input ?: throw AdbConnectionException("Belum terhubung ke STB.")
        AdbProtocol.writePacket(
            out,
            AdbProtocol.A_OPEN,
            localId,
            0,
            (service + "\u0000").toByteArray(Charsets.UTF_8),
        )
        while (true) {
            val message = AdbProtocol.readMessage(inp)
            when (message.command) {
                AdbProtocol.A_OKAY -> if (message.arg1 == localId) return message.arg0
                AdbProtocol.A_CLSE -> if (message.arg1 == localId || message.arg0 == localId) {
                    throw AdbStreamException("Layanan ADB ditolak oleh STB.")
                }
                else -> Unit
            }
        }
    }

    private fun executeShellV1(command: String, maxOutputBytes: Int): AdbShellResult {
        val localId = allocateId()
        val remoteId = openService("shell:$command", localId)
        val out = ByteArrayOutputStream()
        while (true) {
            val message = AdbProtocol.readMessage(input!!)
            when (message.command) {
                AdbProtocol.A_WRTE -> if (message.arg1 == localId) {
                    appendLimited(out, message.payload, maxOutputBytes)
                    sendOkay(localId, remoteId)
                }
                AdbProtocol.A_CLSE -> if (message.arg1 == localId) break
                else -> Unit
            }
        }
        return AdbShellResult(out.toString("UTF-8"), "", null)
    }

    private fun executeShellV2(command: String, maxOutputBytes: Int): AdbShellResult {
        val localId = allocateId()
        val remoteId = openService("shell,v2,TERM=xterm-256color,raw:$command", localId)
        val session = ShellV2Session(localId, remoteId, maxOutputBytes)
        if (!session.closed) {
            session.send(shellFrame(SHELL_ID_CLOSE_STDIN, ByteArray(0), 0))
        }
        return if (session.closed) session.result() else session.readUntilClosed()
    }

    private fun sendOkay(localId: Int, remoteId: Int) {
        AdbProtocol.writePacket(output!!, AdbProtocol.A_OKAY, localId, remoteId, AdbProtocol.EMPTY)
    }

    private fun appendLimited(target: ByteArrayOutputStream, data: ByteArray, limit: Int) {
        val remaining = limit - target.size()
        if (remaining <= 0) return
        target.write(data, 0, minOf(remaining, data.size))
    }

    private fun parseFeatures(banner: String): Set<String> {
        val marker = banner.indexOf("features=")
        if (marker < 0) return emptySet()
        val tail = banner.substring(marker + "features=".length)
        val value = tail.substringBefore(';')
        return value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun closeSocketInternal() {
        val current = socket
        socket = null
        input = null
        output = null
        deviceBanner = ""
        deviceFeatures = emptySet()
        if (current != null) runCatching { current.close() }
    }

    private fun closeQuietly(s: Socket) {
        runCatching { s.close() }
        closeSocketInternal()
    }

    private inner class RawInputStream(
        private val localId: Int,
        private val remoteId: Int,
    ) : InputStream() {
        private var buffer: ByteArray = AdbProtocol.EMPTY
        private var position: Int = 0
        private var eof: Boolean = false
        private var closed: Boolean = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (closed) throw IOException("Stream sudah ditutup")
            while (position >= buffer.size) {
                if (eof) return -1
                val message = AdbProtocol.readMessage(input!!)
                if (message.arg1 != localId) continue
                when (message.command) {
                    AdbProtocol.A_WRTE -> {
                        sendOkay(localId, remoteId)
                        buffer = message.payload
                        position = 0
                        if (buffer.isEmpty()) continue
                    }
                    AdbProtocol.A_CLSE -> {
                        eof = true
                        return -1
                    }
                    else -> Unit
                }
            }
            val count = minOf(len, buffer.size - position)
            System.arraycopy(buffer, position, b, off, count)
            position += count
            return count
        }

        fun closeGracefully() {
            if (closed) return
            closed = true
            if (eof) return
            runCatching {
                AdbProtocol.writePacket(output!!, AdbProtocol.A_CLSE, localId, remoteId, AdbProtocol.EMPTY)
            }
            val s = socket ?: return
            val previousTimeout = runCatching { s.soTimeout }.getOrDefault(0)
            runCatching {
                s.soTimeout = 1_500
                while (true) {
                    val message = AdbProtocol.readMessage(input!!)
                    if (message.arg1 == localId && message.command == AdbProtocol.A_CLSE) break
                }
            }
            if (isConnected) runCatching { s.soTimeout = previousTimeout }
        }

        override fun close() {
            closeGracefully()
        }
    }

    private inner class ShellV2Session(
        private val localId: Int,
        private val remoteId: Int,
        private val maxOutputBytes: Int,
    ) {
        private val stdout = ByteArrayOutputStream()
        private val stderr = ByteArrayOutputStream()
        private var pending = ByteArray(0)
        private var exitCode: Int? = null

        var closed: Boolean = false
            private set

        fun send(frame: ByteArray) {
            if (closed) return
            AdbProtocol.writePacket(output!!, AdbProtocol.A_WRTE, localId, remoteId, frame)
            awaitAck()
        }

        private fun awaitAck() {
            while (!closed) {
                val message = AdbProtocol.readMessage(input!!)
                if (message.arg1 != localId) continue
                when (message.command) {
                    AdbProtocol.A_OKAY -> return
                    AdbProtocol.A_WRTE -> {
                        feed(message.payload)
                        sendOkay(localId, remoteId)
                    }
                    AdbProtocol.A_CLSE -> {
                        closed = true
                        return
                    }
                    else -> Unit
                }
            }
        }

        fun readUntilClosed(): AdbShellResult {
            while (!closed) {
                val message = AdbProtocol.readMessage(input!!)
                if (message.arg1 != localId) continue
                when (message.command) {
                    AdbProtocol.A_WRTE -> {
                        feed(message.payload)
                        sendOkay(localId, remoteId)
                    }
                    AdbProtocol.A_CLSE -> closed = true
                    else -> Unit
                }
            }
            return result()
        }

        fun result(): AdbShellResult = AdbShellResult(
            stdout = stdout.toString("UTF-8"),
            stderr = stderr.toString("UTF-8"),
            exitCode = exitCode,
        )

        private fun feed(data: ByteArray) {
            if (data.isEmpty()) return
            val combined = ByteArray(pending.size + data.size)
            System.arraycopy(pending, 0, combined, 0, pending.size)
            System.arraycopy(data, 0, combined, pending.size, data.size)
            var offset = 0
            while (combined.size - offset >= SHELL_HEADER_SIZE) {
                val id = combined[offset].toInt() and 0xff
                val length = readIntLe(combined, offset + 1)
                if (length < 0 || length > 32 * 1024 * 1024) {
                    throw AdbProtocolException("Paket shell v2 tidak valid")
                }
                if (combined.size - offset - SHELL_HEADER_SIZE < length) break
                val start = offset + SHELL_HEADER_SIZE
                val payload = combined.copyOfRange(start, start + length)
                handleFrame(id, payload)
                offset = start + length
            }
            pending = if (offset >= combined.size) ByteArray(0) else combined.copyOfRange(offset, combined.size)
        }

        private fun handleFrame(id: Int, payload: ByteArray) {
            when (id) {
                SHELL_ID_STDOUT -> appendLimited(stdout, payload, maxOutputBytes)
                SHELL_ID_STDERR -> appendLimited(stderr, payload, maxOutputBytes)
                SHELL_ID_EXIT -> if (payload.isNotEmpty()) exitCode = payload[0].toInt() and 0xff
                else -> Unit
            }
        }
    }

    companion object {
        private const val SHELL_HEADER_SIZE = 5
        private const val SHELL_ID_STDIN = 0
        private const val SHELL_ID_STDOUT = 1
        private const val SHELL_ID_STDERR = 2
        private const val SHELL_ID_EXIT = 3
        private const val SHELL_ID_CLOSE_STDIN = 4

        fun shellFrame(id: Int, data: ByteArray, length: Int): ByteArray {
            val frame = ByteArray(SHELL_HEADER_SIZE + length)
            frame[0] = id.toByte()
            frame[1] = (length and 0xff).toByte()
            frame[2] = ((length ushr 8) and 0xff).toByte()
            frame[3] = ((length ushr 16) and 0xff).toByte()
            frame[4] = ((length ushr 24) and 0xff).toByte()
            if (length > 0) System.arraycopy(data, 0, frame, SHELL_HEADER_SIZE, length)
            return frame
        }

        fun readIntLe(data: ByteArray, offset: Int): Int {
            return (data[offset].toInt() and 0xff) or
                ((data[offset + 1].toInt() and 0xff) shl 8) or
                ((data[offset + 2].toInt() and 0xff) shl 16) or
                ((data[offset + 3].toInt() and 0xff) shl 24)
        }
    }
}
