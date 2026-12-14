package app.tether.helper

import java.io.File

/** Startup trace of the helper process, written where the app (and only the app) can read it back. */
object Trace {
    private const val PATH = "/storage/emulated/0/Android/data/app.tether.android/files/helper-trace.txt"
    fun reset() { runCatching { File(PATH).apply { parentFile?.mkdirs(); writeText("") ; setReadable(true, false) } } }
    fun log(msg: String) { runCatching { File(PATH).appendText("${System.currentTimeMillis() % 100000} $msg\n") } }
    fun read(path: String = PATH): String = runCatching { File(path).readText().takeLast(600) }.getOrDefault("")
}
