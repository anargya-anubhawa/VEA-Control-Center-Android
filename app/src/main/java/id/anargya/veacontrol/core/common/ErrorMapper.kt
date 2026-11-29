package id.anargya.veacontrol.core.common

import id.anargya.veacontrol.core.ssh.HostKeyMismatchException
import id.anargya.veacontrol.core.ssh.HostKeyNotPinnedException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Maps low-level exceptions (SSH/IO/protocol) to a user-facing [AppError]. Central place so
 * every screen shows consistent, human messages. The raw message is preserved only as
 * technical detail for the "Lihat detail teknis" expander.
 */
object ErrorMapper {
    fun map(error: Throwable): AppError {
        val detail = error.message
        return when (error) {
            is HostKeyMismatchException -> AppError.HostKey(changed = true, technical = detail)
            is HostKeyNotPinnedException -> AppError.HostKey(changed = false, technical = detail)
            is SocketTimeoutException -> AppError.Network(detail)
            is UnknownHostException -> AppError.Network(detail)
            is SSLException -> AppError.Network(detail)
            is IOException -> {
                val msg = detail.orEmpty()
                when {
                    msg.contains("ECONNREFUSED", true) -> AppError.BotUnreachable(detail)
                    msg.contains("Authentication", true) || msg.contains("auth", true) ->
                        AppError.Auth(detail)
                    msg.contains("timed out", true) || msg.contains("timeout", true) ->
                        AppError.Network(detail)
                    msg.contains("unknown request", true) || msg.contains("protocol", true) ->
                        AppError.Protocol(detail)
                    else -> AppError.Network(detail)
                }
            }
            is IllegalArgumentException -> AppError.Validation(
                detail ?: "Input tidak valid.",
                technical = detail
            )
            else -> AppError.Unknown(detail)
        }
    }

    /** True when the error is a class name we recognise (SSH/protocol), for classification tests. */
    fun isRecognised(error: Throwable): Boolean = map(error) !is AppError.Unknown
}
