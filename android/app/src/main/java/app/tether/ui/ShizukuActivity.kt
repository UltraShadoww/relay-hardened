package app.tether.ui

import android.content.Intent
import android.net.Uri
import app.tether.shizuku.ShizukuHelper

/** Onboarding: Tether reaches the shell only through Shizuku. */
class ShizukuActivity : Screen() {
    override fun build() {
        topBar("Shizuku", true)
        val running = ShizukuHelper.running()
        val ok = ShizukuHelper.permitted()
        val c = card()
        row(c, null, if (running) Tone.OK else Tone.WARN, "Shizuku is " + (if (running) "running" else "not running"),
            if (running) null else "Install Shizuku, then start it (Developer options > Wireless debugging).")
        row(c, null, if (ok) Tone.OK else Tone.NEUTRAL, "Tether is " + (if (ok) "granted" else "not granted"),
            if (ok) null else "Tap the button below, then allow Tether in the Shizuku prompt.")
        content.addView(muted("Install and start Shizuku, then grant Tether. Tether has no internet permission; Shizuku is used only to start its call-audio helper."))
        if (!ok) primary("Request permission") {
            if (running) ShizukuHelper.requestPermission()
            else runCatching { packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { startActivity(it) } }
            main.postDelayed({ if (!isFinishing) render() }, 1500)
        } else primary("Start helper now") {
            Thread { app.hub.helper.ensureRunning(); main.post { if (!isFinishing) render() } }.start()
        }
    }
}
