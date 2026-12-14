package app.tether.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import app.tether.helper.HelperService
import app.tether.helper.ITetherHelper
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Shizuku: the only way Tether reaches the shell identity. Binds the helper user service (uid 2000). */
object ShizukuHelper {
    const val TAG = "Tether"
    const val REQ_CODE = 4711

    @Volatile private var svc: ITetherHelper? = null
    @Volatile private var bindLatch: CountDownLatch? = null
    @Volatile var lastSetup: String? = null; private set
    @Volatile var onChange: (() -> Unit)? = null

    @Volatile private var events = ""

    private fun shizukuInfo(): String = runCatching {
        "Shizuku api ${Shizuku.getVersion()} patch ${Shizuku.getServerPatchVersion()} uid ${Shizuku.getUid()} ${if (Shizuku.isPreV11()) "pre-v11" else ""}"
    }.getOrElse { "Shizuku info unavailable: ${it.message}" }

    fun service(): ITetherHelper? = svc?.takeIf { it.asBinder().isBinderAlive }

    /** Shizuku is installed and running (its binder is here). */
    fun running(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun permitted(): Boolean = running() && runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun requestPermission() { runCatching { Shizuku.requestPermission(REQ_CODE) } }

    private val conn = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                svc = ITetherHelper.Stub.asInterface(binder)
                Log.i(TAG, "Shizuku helper service connected")
            }
            bindLatch?.countDown()
            onChange?.invoke()
        }
        override fun onServiceDisconnected(name: ComponentName?) { svc = null; events += "disconnected;"; onChange?.invoke() }
        override fun onNullBinding(name: ComponentName?) { events += "null-binding;"; bindLatch?.countDown() }
        override fun onBindingDied(name: ComponentName?) { events += "binding-died;"; bindLatch?.countDown() }
    }

    private fun args(ctx: Context) = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, HelperService::class.java.name))
        .processNameSuffix("helper").daemon(false).debuggable(false)
        .version(runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt() }.getOrDefault(1))

    /** Null when the helper service is bound, else why not. */
    @Synchronized fun ensureBound(ctx: Context, waitMs: Long): String? {
        if (service() != null) return null
        if (!running()) return "Shizuku is not running: start it first"
        if (!permitted()) return "Shizuku has not granted Tether yet"
        val latch = CountDownLatch(1)
        bindLatch = latch
        events = ""
        try {
            Shizuku.bindUserService(args(ctx), conn)
        } catch (t: Throwable) {
            return "could not bind the helper: ${t.message}"
        }
        latch.await(waitMs, TimeUnit.MILLISECONDS)
        val s = service() ?: return "the helper service did not start (Shizuku could not launch it). ${shizukuInfo()}; events: ${events.ifEmpty { "none" }}; Helper trace: " +
            (readTrace(ctx).ifBlank { "none: the helper process never ran" }) + "\nSystem log: " + diagLog(ctx)
        val le = runCatching { s.lockError() }.getOrDefault("")
        if (le.isNotEmpty()) { lastSetup = "network lock failed: $le"; return "network lock failed: $le" }
        runCatching { lastSetup = s.setup(ctx.packageName) }.onFailure { lastSetup = "setup failed: ${it.message}" }
        Log.i(TAG, "helper setup: $lastSetup")
        return null
    }

    /** Starts the tiny DiagService through Shizuku and asks it for the relevant system-log lines. */
    private fun diagLog(ctx: Context): String {
        val latch = CountDownLatch(1)
        var b: IBinder? = null
        val c = object : android.content.ServiceConnection {
            override fun onServiceConnected(n: ComponentName?, s: IBinder?) { b = s; latch.countDown() }
            override fun onServiceDisconnected(n: ComponentName?) {}
        }
        return try {
            Shizuku.bindUserService(Shizuku.UserServiceArgs(ComponentName(ctx.packageName, DiagService::class.java.name))
                .processNameSuffix("diag").daemon(false).debuggable(false).version(1), c)
            if (!latch.await(15, TimeUnit.SECONDS)) return "the diagnostic service did not start either: Shizuku cannot start any service of this app"
            val d = android.os.Parcel.obtain(); val rp = android.os.Parcel.obtain()
            try { b!!.transact(1, d, rp, 0); rp.readException(); rp.readString() ?: "" } finally { d.recycle(); rp.recycle() }
        } catch (t: Throwable) { "diag error: ${t.message}" }
    }

    private fun readTrace(ctx: Context): String = runCatching {
        java.io.File(ctx.getExternalFilesDir(null), "helper-trace.txt").readText().takeLast(500)
    }.getOrDefault("")

    fun netLockJson(ctx: Context): String? = runCatching { service()?.netLock(ctx.packageName) }.getOrNull()
}
