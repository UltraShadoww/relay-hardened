package app.tether.helper

import android.system.Os
import android.system.OsConstants
import java.io.File

/** Read-only checks shared by the app and the helper: no native code, no java.net. */
object NetProbe {
    /** The `Seccomp:` line of /proc/self/status: 0 off, 1 strict, 2 filter. -1 when unreadable. */
    fun seccompMode(): Int = runCatching {
        File("/proc/self/status").readLines().firstOrNull { it.startsWith("Seccomp:") }?.substringAfter(':')?.trim()?.toInt()
    }.getOrNull() ?: -1

    /** Creates (never connects) an AF_INET socket. True when creating it FAILED, as it must. */
    fun inetBlocked(): Boolean = try {
        val fd = Os.socket(OsConstants.AF_INET, OsConstants.SOCK_STREAM, 0)
        runCatching { Os.close(fd) }
        false
    } catch (e: android.system.ErrnoException) {
        true
    }
}

/** Installs the seccomp filter in the helper process. Fails closed: any problem throws and the service never starts. */
object NetLock {
    @JvmStatic private external fun nativeInstall(): Int

    fun install() {
        try {
            System.loadLibrary("netlock")
        } catch (e: UnsatisfiedLinkError) {
            // Shizuku's process may not have the app's lib dir on its path: load from next to the APK instead.
            val apk = System.getProperty("java.class.path")?.split(':')?.firstOrNull { it.endsWith(".apk") }
                ?: throw IllegalStateException("netlock library not found: ${e.message}")
            val abi = if (android.os.Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("arm64") == true) "arm64" else "arm"
            val f = File(File(apk).parentFile, "lib/$abi/libnetlock.so")
            check(f.exists()) { "netlock library missing: ${f.path} (${e.message})" }
            System.load(f.path)
        }
        val r = nativeInstall()
        check(r == 0) { "seccomp network lock failed: $r" }
        check(NetProbe.seccompMode() == 2) { "seccomp is not active (mode ${NetProbe.seccompMode()})" }
        check(NetProbe.inetBlocked()) { "AF_INET socket creation still works" }
    }
}
