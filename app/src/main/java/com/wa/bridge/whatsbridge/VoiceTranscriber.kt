package com.wa.bridge.whatsbridge

/**
 * Speech recognition inside `libwhatsbridge_rs.so` (`rustbridge/src/transcribe.rs`). Works on files
 * already on the phone and sends nothing anywhere.
 *
 * Call everything from one thread: the native side keeps that thread on the phone's fast cores.
 */
object VoiceTranscriber {
    /** Where the sound comes from and the text goes. Both are called on the transcribing thread. */
    interface Io {
        /** The next stretch of 16 kHz mono sound, or null at the end. */
        fun read(): ShortArray?

        /** The text so far. Return false to stop. */
        fun onText(text: String): Boolean
    }

    /** Loads the models. Throws when a file is broken. */
    fun open(model: String, vad: String, paragraphs: String): Long {
        checkLoaded()
        return nativeOpen(model, vad, paragraphs)
    }

    fun close(handle: Long) = nativeClose(handle)

    /** The text of a recording, or null if [io] stopped it. [names] helps it spell people's names. */
    fun transcribe(handle: Long, language: String, names: List<String>, io: Io): String? =
        nativeTranscribe(handle, language, names.joinToString("\n") { it.replace('\n', ' ') }, io)

    /** The likeliest languages of [pcm] (16 kHz mono) and how likely each is. Empty when nobody speaks. */
    fun detect(detector: String, vad: String, candidates: List<String>, pcm: ShortArray): List<Pair<String, Float>> {
        checkLoaded()
        return nativeDetect(detector, vad, candidates.joinToString(","), pcm)
            .split(',')
            .filter { '=' in it }
            .map { it.substringBefore('=') to (it.substringAfter('=').toFloatOrNull() ?: 0f) }
    }

    private fun checkLoaded() {
        check(Whatsbridge.isNativeLoaded) { "Native library not loaded" }
    }

    private external fun nativeOpen(model: String, vad: String, paragraphs: String): Long
    private external fun nativeClose(handle: Long)
    private external fun nativeTranscribe(handle: Long, language: String, names: String, io: Io): String?
    private external fun nativeDetect(detector: String, vad: String, candidates: String, pcm: ShortArray): String
}
