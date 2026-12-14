package app.tether.shizuku

import java.net.ServerSocket
import java.net.Socket
import java.net.SocketImpl
import java.net.URL
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory

/** In-process Java guards: no http/https/ftp URL handler and no java.net Socket / ServerSocket can be created. */
object JavaGuards {
    @Volatile var urlGuard = false; private set
    @Volatile var socketGuard = false; private set
    @Volatile var serverGuard = false; private set

    fun install() {
        urlGuard = runCatching {
            URL.setURLStreamHandlerFactory(URLStreamHandlerFactory { proto ->
                if (proto == "http" || proto == "https" || proto == "ftp") object : URLStreamHandler() {
                    override fun openConnection(u: URL?): java.net.URLConnection = throw SecurityException("network is locked")
                } else null
            })
            true
        }.getOrDefault(false)
        socketGuard = runCatching { Socket.setSocketImplFactory { throw SecurityException("network is locked") }; true }.getOrDefault(false)
        serverGuard = runCatching { ServerSocket.setSocketFactory { throw SecurityException("network is locked") }; true }.getOrDefault(false)
    }

    fun all() = urlGuard && socketGuard && serverGuard
}
