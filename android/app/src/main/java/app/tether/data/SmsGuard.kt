package app.tether.data

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import app.tether.R
import app.tether.TetherApp

/** Guard rails on outgoing texts: a notification for each, at most 10 per 10 minutes and 3 per minute to one number. */
object SmsGuard {
    private const val WINDOW_MS = 10 * 60_000L
    private const val MAX_TOTAL = 10
    private const val MAX_SAME_PER_MIN = 3
    private val sent = ArrayDeque<Pair<Long, String>>()
    private var notifId = 5000

    /** Null when allowed (and recorded + announced); else the error to return to the client. */
    @Synchronized fun check(ctx: Context, to: String, body: String): String? {
        val now = System.currentTimeMillis()
        while (sent.isNotEmpty() && now - sent.first().first > WINDOW_MS) sent.removeFirst()
        if (sent.size >= MAX_TOTAL) return "text refused: more than $MAX_TOTAL texts in 10 minutes"
        val key = to.filter { it.isDigit() || it == '+' }
        if (sent.count { it.second == key && now - it.first <= 60_000L } >= MAX_SAME_PER_MIN) return "text refused: more than $MAX_SAME_PER_MIN texts to this number in a minute"
        sent.addLast(now to key)
        runCatching {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.notify(notifId++.also { if (notifId > 5200) notifId = 5000 }, Notification.Builder(ctx, TetherApp.CH_SMSOUT)
                .setSmallIcon(R.drawable.ic_tether).setContentTitle("Text sent to $to")
                .setContentText(body.take(40)).setAutoCancel(true).build())
        }
        return null
    }
}
