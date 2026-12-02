package com.wa.beastclient.core.calling

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/** True while our outgoing call is ringing on the other side and nobody has answered yet (#346). */
internal fun shouldPlayOutgoingRingback(state: CallUiState): Boolean =
    state.direction == CallDirection.OUTGOING &&
        state.phase == CallPhase.DIALING &&
        !state.peerAccepted &&
        state.statusText == "Ringing…"

/**
 * Plays the standard ringback tone ("ring… ring…") from the phone's own tone generator, so
 * there is no audio file. It plays on the voice-call stream, so it follows earpiece/speaker.
 */
internal class OutgoingRingback {
    private var tone: ToneGenerator? = null

    fun start() {
        if (tone != null) return
        tone = runCatching {
            ToneGenerator(AudioManager.STREAM_VOICE_CALL, RINGBACK_VOLUME).also {
                it.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            }
        }.onFailure { Log.w(TAG, "Ringback tone unavailable: ${it.message}") }.getOrNull()
    }

    fun stop() {
        val t = tone ?: return
        tone = null
        runCatching { t.stopTone() }
        runCatching { t.release() }
    }

    private companion object {
        const val TAG = "OutgoingRingback"
        const val RINGBACK_VOLUME = 70
    }
}
