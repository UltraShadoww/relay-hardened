package app.tether.ui

import app.tether.shizuku.NetLockCheck

/** "Network lock": what stops this app and its helper from reaching the internet, checked live. */
class NetLockActivity : Screen() {
    @Volatile private var rows: List<NetLockCheck.Row>? = null

    override fun build() {
        topBar("Network lock", true)
        val r = rows
        if (r == null) {
            content.addView(muted("Checking..."))
            Thread { rows = NetLockCheck.run(this); main.post { if (!isFinishing) render() } }.start()
            return
        }
        val c = card()
        for (x in r) row(c, null, if (x.ok) Tone.OK else Tone.BAD, x.label, x.detail)
        primary("Check again") { rows = null; render() }
    }
}
