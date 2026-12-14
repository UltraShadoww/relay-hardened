package app.tether.shizuku

import android.os.Binder
import android.os.Parcel

/** Tiny Shizuku user service (shell uid) that only reads the system log, to explain why the helper died. No network, no native code. */
class DiagService : Binder() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == 1) {
            val out = try {
                val p = ProcessBuilder("logcat", "-d", "-t", "1500").redirectErrorStream(true).start()
                val lines = p.inputStream.bufferedReader().readLines()
                p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
                lines.filter { Regex("tether|UserService|ShizukuServer|FATAL|AndroidRuntime|seccomp|SIGSYS", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                    .takeLast(14).joinToString("\n") { it.take(200) }
            } catch (t: Throwable) { "diag failed: ${t.message}" }
            reply?.writeNoException()
            reply?.writeString(out)
            return true
        }
        return super.onTransact(code, data, reply, flags)
    }
}
