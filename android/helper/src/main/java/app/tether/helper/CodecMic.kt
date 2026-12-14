package app.tether.helper

/** Root codec-mic control was removed in the hardened build: every call is a no-op. */
object CodecMic {
    const val note = "removed"
    val ready = false
    val earpieceReady = false
    fun probe(silence: CallAudio.Silence, mixerPaths: () -> List<String>, rootAsked: () -> Boolean = { false }) {}
    fun release() {}
    fun restore() {}
    fun set(on: Boolean): Boolean = false
    fun earpiece(on: Boolean): Boolean = false
}
