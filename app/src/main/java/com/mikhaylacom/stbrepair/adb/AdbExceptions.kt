package com.mikhaylacom.stbrepair.adb

open class AdbException(message: String, cause: Throwable? = null) : Exception(message, cause)

class AdbConnectionException(message: String, cause: Throwable? = null) : AdbException(message, cause)
class AdbAuthenticationException(message: String, cause: Throwable? = null) : AdbException(message, cause)
class AdbTimeoutException(message: String, cause: Throwable? = null) : AdbException(message, cause)
class AdbProtocolException(message: String, cause: Throwable? = null) : AdbException(message, cause)
class AdbStreamException(message: String, cause: Throwable? = null) : AdbException(message, cause)

enum class AdbAuthStage {
    CONNECTING,
    SIGNING,
    WAITING_FOR_APPROVAL,
    CONNECTED,
}

data class AdbShellResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int?,
) {
    val combined: String
        get() = when {
            stderr.isBlank() -> stdout
            stdout.isBlank() -> stderr
            else -> stdout + "\n" + stderr
        }

    val success: Boolean
        get() = exitCode == null || exitCode == 0
}
