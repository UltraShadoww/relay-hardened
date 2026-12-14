package app.tether.ui

import android.graphics.Typeface
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import app.tether.R

/**
 * Help and diagnostics: what stands between this phone and call audio (with the fix), the audio helper, the
 * self-test, the link log, the problem report, TCP debugging, and the project on GitHub.
 */
class HelpActivity : Screen() {

    override fun build() {
        topBar(getString(R.string.ui_help), true)
        showProblems()

        val audio = card()
        header(audio, getString(R.string.ui_call_audio))
        if (app.hub.helper.audioLevel() == "fallback") audio.addView(muted(getString(R.string.audio_android11_12)).apply { setPadding(0, dp(4), 0, dp(4)) })
        val h = app.hub.audio.helperStatus()
        val running = helperRunning()
        row(audio, R.drawable.ic_ui_graphic_eq, if (running) Tone.OK else Tone.WARN, getString(R.string.step_helper),
            if (running) getString(R.string.helper_running, h.optString("method", "auto")) +
                (h.optString("capture").takeIf { it.isNotEmpty() }?.let { " · " + getString(R.string.helper_capture, it) } ?: "")
            else app.hub.helper.failure?.let { getString(R.string.helper_failed, it) } ?: getString(R.string.helper_stopped),
            end = if (running) null else link(getString(R.string.action_start)) {
                android.widget.Toast.makeText(this, R.string.helper_starting, android.widget.Toast.LENGTH_SHORT).show()
                Thread {
                    val err = app.hub.helper.ensureRunning(); app.hub.refresh()
                    main.post {
                        android.widget.Toast.makeText(this, if (err == null) getString(R.string.helper_started) else getString(R.string.helper_failed, err),
                            android.widget.Toast.LENGTH_LONG).show()
                        render()
                    }
                }.start()
            })
        row(audio, R.drawable.ic_ui_wifi, if (wirelessDebuggingDone()) Tone.OK else Tone.NEUTRAL, "Shizuku",
            if (wirelessDebuggingDone()) "Running and granted" else "Not ready",
            end = link("Setup") { startShizukuSetup() })

        // The self-test's last result, one line per method, as the helper reports it.
        val test = card()
        header(test, getString(R.string.ui_selftest))
        app.hub.lastSelftest?.let { st ->
            val methods = st.optJSONArray("methods")
            val lines = (0 until (methods?.length() ?: 0)).joinToString("\n") {
                val m = methods!!.getJSONObject(it); "${if (m.optBoolean("ok")) "✓" else "✗"} ${m.optString("name")}  ${m.optString("note")}"
            }
            test.addView(muted(getString(R.string.selftest_result, st.optString("chosen", "–")) + "\n" + lines).apply {
                typeface = Typeface.MONOSPACE; textDirection = View.TEXT_DIRECTION_LTR; setPadding(0, dp(4), 0, dp(4))
            })
        } ?: test.addView(muted(getString(R.string.ui_selftest_none)).apply { setPadding(0, dp(4), 0, dp(4)) })
        test.addView(chip(getString(R.string.ui_run_selftest), R.drawable.ic_ui_graphic_eq) { Thread { app.hub.selftest() }.start() },
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); bottomMargin = dp(4) })

        val tools = card()
        row(tools, R.drawable.ic_ui_list_alt, Tone.NEUTRAL, getString(R.string.link_log), getString(R.string.ui_link_log_sub), end = chevron()) { showLinkLog() }

        val project = card()
        header(project, getString(R.string.ui_project))
        row(project, R.drawable.ic_ui_code, Tone.ACCENT, getString(R.string.ui_github), getString(R.string.ui_github_sub),
            end = icon(R.drawable.ic_ui_open_in_new)) { openWeb(REPO) }
        row(project, R.drawable.ic_ui_bug_report, Tone.NEUTRAL, getString(R.string.ui_report_issue), getString(R.string.ui_report_issue_sub),
            end = icon(R.drawable.ic_ui_open_in_new)) { openWeb(NEW_ISSUE) }
        content.addView(muted(getString(R.string.ui_licence, versionName())).apply {
            textAlignment = View.TEXT_ALIGNMENT_CENTER; setPadding(0, dp(8), 0, dp(8))
        })
    }

    private fun icon(res: Int) = chevron().apply { setImageResource(res) }
}
