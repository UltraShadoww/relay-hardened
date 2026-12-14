package app.tether.helper

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/** One end of the app<->helper frame channel: a Unix socketpair handed over through the Shizuku binder (no TCP). */
class Chan(private val pfd: ParcelFileDescriptor) : Closeable {
    val input: InputStream = FileInputStream(pfd.fileDescriptor)
    val output: OutputStream = FileOutputStream(pfd.fileDescriptor)
    @Volatile private var closed = false

    override fun close() {
        if (closed) return
        closed = true
        // shutdown() wakes a thread blocked in read(); close() alone does not.
        runCatching { Os.shutdown(pfd.fileDescriptor, OsConstants.SHUT_RDWR) }
        runCatching { pfd.close() }
    }
}
