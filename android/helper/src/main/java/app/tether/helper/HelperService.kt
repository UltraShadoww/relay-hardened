package app.tether.helper

import android.os.ParcelFileDescriptor
import org.json.JSONObject
import kotlin.system.exitProcess

/**
 * The helper as a Shizuku user service (uid 2000). The first thing it does is lock its own network access:
 * if that fails the constructor throws and Shizuku never hands the binder out.
 */
class HelperService : ITetherHelper.Stub() {
    private var server: HelperMain.Server? = null
    private var lockError: String = ""
    private val envStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    // Fail closed: if the network lock cannot be installed nothing else is started; only lockError() answers, so the app can say why.
    init {
        try {
            NetLock.install()
            // ShellEnv starts lazily on first audio use: Shizuku's starter must hand our binder back first.
            server = HelperMain.Server().also { it.start() }
        } catch (t: Throwable) {
            lockError = "${t.javaClass.simpleName}: ${t.message}"
            server = null
        }
    }

    override fun lockError(): String = lockError

    private fun locked() { check(lockError.isEmpty() && server != null) { "helper disabled: $lockError" } }

    override fun destroy() { exitProcess(0) }

    override fun openChannel(): ParcelFileDescriptor {
        locked()
        // Shizuku has handed our binder back by now: build the shell identity once, early, before any audio stream is opened.
        if (envStarted.compareAndSet(false, true)) Thread({ runCatching { ShellEnv.init() } }, "shell-env").start()
        val pair = ParcelFileDescriptor.createSocketPair()
        server!!.attach(Chan(pair[0]))
        return pair[1]
    }

    override fun setup(pkg: String): String {
        locked()
        require(Regex("[A-Za-z0-9_.]+").matches(pkg))
        val sb = StringBuilder()
        val perms = mutableListOf("READ_SMS", "RECEIVE_SMS", "SEND_SMS", "READ_CONTACTS", "WRITE_CONTACTS", "READ_CALL_LOG",
            "WRITE_CALL_LOG", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "ANSWER_PHONE_CALLS")
        if (android.os.Build.VERSION.SDK_INT >= 31) perms += listOf("BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE")
        if (android.os.Build.VERSION.SDK_INT >= 33) perms += "POST_NOTIFICATIONS"
        for (p in perms) sb.append(Exec.run("pm", "grant", pkg, "android.permission.$p")).append('\n')
        sb.append(Exec.run("appops", "set", pkg, "WRITE_SMS", "allow")).append('\n')
        if (android.os.Build.VERSION.SDK_INT >= 31) sb.append(Exec.run("appops", "set", pkg, "SCHEDULE_EXACT_ALARM", "allow")).append('\n')
        sb.append(Exec.run("cmd", "deviceidle", "whitelist", "+$pkg")).append('\n')
        sb.append(denyNetwork(pkg))
        return sb.toString()
    }

    private fun denyNetwork(pkg: String): String {
        if (android.os.Build.VERSION.SDK_INT < 34) return "deny-list: needs Android 14+\n"
        // The per-app rule only bites while firewall chain 3 is on; both are cleared by a reboot, so this runs on every start.
        val chain = Exec.run("cmd", "connectivity", "set-chain3-enabled", "true")
        return chain + "\n" + Exec.run("cmd", "connectivity", "set-package-networking-enabled", "false", pkg)
    }

    override fun netLock(pkg: String): String {
        if (lockError.isNotEmpty()) return JSONObject().put("uid", android.os.Process.myUid()).put("seccomp", -1).put("inetBlocked", false).put("denied", false).put("error", lockError).toString()
        require(Regex("[A-Za-z0-9_.]+").matches(pkg))
        if (android.os.Build.VERSION.SDK_INT >= 34) denyNetwork(pkg)   // re-asserted on every status read
        val chainOn = android.os.Build.VERSION.SDK_INT >= 34 &&
            Exec.run("cmd", "connectivity", "get-chain3-enabled").trim() == "chain:enabled"
        val deny = if (android.os.Build.VERSION.SDK_INT >= 34)
            Exec.run("cmd", "connectivity", "get-package-networking-enabled", pkg).trim() else "n/a"
        return JSONObject()
            .put("uid", android.os.Process.myUid())
            .put("seccomp", NetProbe.seccompMode())
            .put("inetBlocked", NetProbe.inetBlocked())
            .put("denyRaw", deny)
            .put("denied", chainOn && deny == "$pkg:deny")
            .put("chainOn", chainOn)
            .toString()
    }
}

internal object Exec {
    fun run(vararg cmd: String): String = try {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)
        out.trim()
    } catch (t: Throwable) { "exec ${cmd.firstOrNull()}: ${t.message}" }
}
