package app.tether.shizuku

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import app.tether.R
import app.tether.TetherApp
import app.tether.helper.NetProbe
import org.json.JSONObject

/** The "Network lock" checks of the app and of the helper. Any failure raises a persistent notification. */
object NetLockCheck {
    class Row(val label: String, val ok: Boolean, val detail: String)

    fun appRows(ctx: Context): List<Row> {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        val holdsInternet = pi.requestedPermissions?.contains("android.permission.INTERNET") == true
        return listOf(
            Row("App holds INTERNET", !holdsInternet, if (holdsInternet) "yes (must be no)" else "no"),
            Row("App: AF_INET socket probe", NetProbe.inetBlocked(), if (NetProbe.inetBlocked()) "creation refused" else "SOCKET CREATED"),
            Row("App: Java guards (URL, Socket, ServerSocket)", JavaGuards.all(), "url=${JavaGuards.urlGuard} socket=${JavaGuards.socketGuard} server=${JavaGuards.serverGuard}"),
        )
    }

    fun helperRows(ctx: Context): List<Row> {
        val j = ShizukuHelper.netLockJson(ctx)?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return listOf(Row("Helper", false, "not running (start Shizuku and grant Tether)"))
        return listOf(
            Row("Helper: seccomp mode", j.optInt("seccomp", -1) == 2, "${j.optInt("seccomp", -1)} (must be 2)"),
            Row("Helper: AF_INET socket probe", j.optBoolean("inetBlocked"), if (j.optBoolean("inetBlocked")) "creation refused" else "SOCKET CREATED"),
            Row("OS deny list for Tether", j.optBoolean("denied"), j.optString("denyRaw")),
        )
    }

    /** Runs all checks; posts (or clears) the persistent notification. Returns the rows. */
    fun run(ctx: Context, includeHelper: Boolean = true): List<Row> {
        val rows = appRows(ctx) + if (includeHelper) helperRows(ctx) else emptyList()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val bad = rows.filter { !it.ok }
        if (bad.isEmpty()) nm.cancel(NOTIF)
        else runCatching {
            nm.notify(NOTIF, Notification.Builder(ctx, TetherApp.CH_NETLOCK).setSmallIcon(R.drawable.ic_tether)
                .setContentTitle("Tether network lock: ${bad.size} check(s) failing")
                .setContentText(bad.joinToString { it.label }).setOngoing(true).build())
        }
        return rows
    }

    private const val NOTIF = 31
}
