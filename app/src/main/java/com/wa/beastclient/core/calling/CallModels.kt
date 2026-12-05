package com.wa.beastclient.core.calling

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import java.util.Locale

enum class CallDirection {
    INCOMING,
    OUTGOING
}

enum class CallPhase {
    IDLE,
    DIALING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDING,
    FAILED
}

enum class CallAudioRoute(@androidx.annotation.StringRes val labelRes: Int) {
    EARPIECE(R.string.call_audio_route_earpiece_label),
    SPEAKER(R.string.call_audio_route_speaker_label),
    BLUETOOTH(R.string.call_audio_route_bluetooth_label),
    WIRED_HEADSET(R.string.call_audio_route_wired_headset_label);

    val label: String get() = appString(labelRes)
}

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val peerJid: String = "",
    val peerFromJid: String = "",
    val peerPhoneDigits: String = "",
    val peerName: String = "",
    val peerAvatarPath: String? = null,
    val senderJid: String = "",
    val senderName: String = "",
    val direction: CallDirection = CallDirection.OUTGOING,
    val isVideo: Boolean = false,
    /**
     * Whether the call started as a video call. Turning video on mid-call changes [isVideo] but
     * not this, so the call log says "Voice call" like WhatsApp does for an upgraded voice call.
     */
    val startedAsVideo: Boolean = false,
    val isGroup: Boolean = false,
    val isMuted: Boolean = false,
    val isCameraOff: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val remoteOrientationDegrees: Int = 0,
    val remoteCodecRotationDegrees: Int = 0,
    val remoteVideoWidth: Int = 640,
    val remoteVideoHeight: Int = 480,
    val localVideoWidth: Int = 480,
    val localVideoHeight: Int = 640,
    val isRtpOrientationActive: Boolean = false,
    val pendingVideoUpgrade: Boolean = false,
    val audioRoute: CallAudioRoute = CallAudioRoute.EARPIECE,
    val availableRoutes: Set<CallAudioRoute> = setOf(CallAudioRoute.EARPIECE, CallAudioRoute.SPEAKER),
    val canAnswerInApp: Boolean = false,
    val peerAccepted: Boolean = false,
    /** The other phone is ringing for our outgoing call (shown as "Ringing…", plays the ringback). */
    val peerRinging: Boolean = false,
    val connectedAtEpochMs: Long = 0L,
    val durationSec: Int = 0,
    val statusText: String = "",
    val errorReason: String? = null,
    val isRecording: Boolean = false,
    val recordingStartedEpochMs: Long = 0L,
    val recordingDurationSec: Int = 0,
    val lastRecordingPath: String? = null,
    val activeAudioEmojiId: String? = null,
    /** Ringtone and vibration stopped for this incoming call; it can still be answered (#421). */
    val ringSilenced: Boolean = false,
    /** The call's network is down for now; the call stays up while it tries to come back. */
    val isReconnecting: Boolean = false,
    /** In a group video call: one tile per person sending video, in the order they started. */
    val groupVideoTiles: List<GroupVideoTile> = emptyList()
)

/**
 * One person's video in a group call, shown as its own tile.
 *
 * [orientationDegrees] is what their phone signals with each picture, [codecRotationDegrees] what
 * the decoder already applies; [hasFrame] turns true once their first picture is on screen.
 */
data class GroupVideoTile(
    val senderJid: String,
    val name: String = "",
    val avatarPath: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val orientationDegrees: Int = 0,
    val codecRotationDegrees: Int = 0,
    val hasFrame: Boolean = false
) {
    val isInProgress: Boolean
        get() = phase != CallPhase.IDLE
}

/**
 * Converts WhatsApp `<video device_orientation="0..3">` quarter turns to clockwise UI rotation
 * degrees (matching `wa-rs` / WhatsApp Web where 1 = 90° CCW = 270° CW, 3 = 90° CW).
 */
internal fun whatsappOrientationToClockwiseDegrees(orientationQuarterTurns: Int): Int =
    when (orientationQuarterTurns and 0x03) {
        1 -> 270
        2 -> 180
        3 -> 90
        else -> 0
    }

internal fun resolveRemoteOrientation(currentDegrees: Int, reportedQuarterTurns: Int): Int =
    if (reportedQuarterTurns in 0..3) whatsappOrientationToClockwiseDegrees(reportedQuarterTurns) else currentDegrees

/**
 * Computes the final clockwise display rotation for remote video:
 * - Android's `MediaCodec -> SurfaceTexture -> TextureView` automatically applies any non-zero
 *   `MediaFormat.KEY_ROTATION` (`codecRotationDegrees`). When the peer also signals the same
 *   rotation via RTP/signaling (`wireOrientationDegrees`), subtract `codecRotationDegrees` instead
 *   of adding it so 90°+90° or 270°+270° never double-rotate to 180° upside down.
 * - When `wireOrientationDegrees == 0` and `codecRotationDegrees != 0`, leave the codec's own
 *   rotation untouched (`0` extra Matrix rotation).
 * - Prevents stale 90°/270° wire quarter-turns from rotating an already-portrait frame sideways.
 */
internal fun resolveEffectiveRemoteDisplayRotation(
    videoWidth: Int,
    videoHeight: Int,
    wireOrientationDegrees: Int,
    codecRotationDegrees: Int = 0,
    manualOffsetDegrees: Int = 0
): Int {
    val normWire = ((wireOrientationDegrees % 360) + 360) % 360
    val normCodec = ((codecRotationDegrees % 360) + 360) % 360
    val remainingWire = if (normWire == 0) {
        0
    } else {
        ((normWire - normCodec) % 360 + 360) % 360
    }
    val effectiveW = if (normCodec == 90 || normCodec == 270) videoHeight else videoWidth
    val effectiveH = if (normCodec == 90 || normCodec == 270) videoWidth else videoHeight
    val normalized = if (effectiveW in 1 until effectiveH && (remainingWire == 90 || remainingWire == 270)) {
        0
    } else {
        remainingWire
    }
    return ((normalized + manualOffsetDegrees) % 360 + 360) % 360
}

/**
 * Extracts dialable phone digits from PN JIDs (`@s.whatsapp.net`) or resolved phone strings while
 * rejecting unmapped `@lid`, group, or broadcast identifiers.
 */
fun extractDialablePhoneDigits(
    primaryJid: String,
    altJid: String = "",
    resolvedPhone: String = ""
): String {
    fun digitsFromUser(candidate: String): String {
        val clean = candidate.trim()
        if (clean.isEmpty()) return ""
        val bare = clean.substringBefore("@").substringBefore(":")
        val digits = bare.filter { it.isDigit() }
        return if (digits.length in 7..16) digits else ""
    }

    val primaryClean = primaryJid.trim()
    val altClean = altJid.trim()
    if (primaryClean.endsWith("@s.whatsapp.net", ignoreCase = true)) {
        val d = digitsFromUser(primaryClean)
        if (d.isNotEmpty()) return d
    }
    if (altClean.endsWith("@s.whatsapp.net", ignoreCase = true)) {
        val d = digitsFromUser(altClean)
        if (d.isNotEmpty()) return d
    }
    val explicit = resolvedPhone.trim()
    if (explicit.isNotEmpty() && !explicit.contains("@lid", ignoreCase = true) && !explicit.contains("@g.us", ignoreCase = true)) {
        val d = digitsFromUser(explicit)
        if (d.isNotEmpty()) return d
    }
    return ""
}

fun isColdCallBlocked(
    isSavedContact: Boolean,
    messageCount: Int,
    isGroup: Boolean
): Boolean = !isGroup && !isSavedContact && messageCount <= 0

/** How long Wupp waits before asking WhatsApp to start a group call again after error 427 (#307). */
internal const val GROUP_CALL_REFUSED_COOLDOWN_MS = 4L * 60 * 60 * 1000

internal val GROUP_CALL_NOT_ALLOWED_MESSAGE: String
    get() = appString(R.string.call_models_whatsapp_doesn_t_let_this_account)

/**
 * True when WhatsApp refused a group call offer with error 427, which it sends when group
 * calling from a linked device is not enabled for the account.
 */
internal fun isGroupCallNotAllowedError(message: String?): Boolean =
    message != null && GROUP_CALL_427_PATTERN.containsMatchIn(message)

private val GROUP_CALL_427_PATTERN = Regex("""rejected with error 427\b""", RegexOption.IGNORE_CASE)

/**
 * True while a 427 refusal at [refusedAtMs] is recent enough that Wupp should not send another
 * group call offer. A clock that moved backwards ends the wait instead of stretching it.
 */
internal fun isGroupCallCooldownActive(refusedAtMs: Long, nowMs: Long): Boolean {
    if (refusedAtMs <= 0L) return false
    val elapsed = nowMs - refusedAtMs
    return elapsed in 0 until GROUP_CALL_REFUSED_COOLDOWN_MS
}

/**
 * Returns true for non-callable system/AI endpoints (Meta AI bot, newsletters, status).
 */
fun isMetaAiCallBlocked(peerJid: String): Boolean {
    val clean = peerJid.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return false
    if (clean.endsWith("@bot") || clean.endsWith("@newsletter") || clean == "status@broadcast") {
        return true
    }
    val bareDigits = clean.substringBefore("@").substringBefore(":").filter { it.isDigit() }
    return bareDigits == "13135550002"
}

/**
 * Shows the local camera feed as a floating mini PiP only when remote peer video is active and
 * views are not swapped; otherwise shows local camera full-screen like WhatsApp/MBWhatsApp.
 */
/**
 * The name on a group call tile: the name the phone knows for them, else their number, else ""
 * (the tile then says "Participant").
 */
internal fun groupTileDisplayName(jid: String, resolvedName: String, resolvedPhone: String): String {
    resolvedName.trim().takeIf { it.isNotEmpty() }?.let { return it }
    val digits = resolvedPhone.filter(Char::isDigit).ifEmpty {
        if (jid.endsWith("@s.whatsapp.net")) jid.substringBefore('@').filter(Char::isDigit) else ""
    }
    return if (digits.isNotEmpty()) "+$digits" else ""
}

/**
 * How a group call's video tiles sit on screen: rows of up to two, top to bottom. One or two
 * people get full-width tiles stacked; three or more go two per row, with an odd last one taking
 * the whole row.
 */
internal fun groupVideoTileRows(count: Int): List<Int> {
    if (count <= 0) return emptyList()
    if (count <= 2) return List(count) { 1 }
    return List((count + 1) / 2) { row -> if (row * 2 + 1 < count) 2 else 1 }
}

internal fun shouldShowLocalPreviewAsPip(
    hasRemoteVideo: Boolean,
    effectiveSwapped: Boolean
): Boolean = hasRemoteVideo && !effectiveSwapped

/** Formats active call duration as `MM:SS` or `HH:MM:SS`. */
fun formatCallTimer(durationSec: Int): String {
    val safe = durationSec.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

internal fun shouldDismissCallFromGoSignal(
    current: CallUiState,
    signalCallId: String
): Boolean {
    if (current.phase == CallPhase.IDLE) return false
    if (signalCallId.isBlank() || current.callId.isBlank()) return true
    return current.callId == signalCallId
}

internal sealed interface CallStateUpdateDecision {
    data object Ignore : CallStateUpdateDecision
    data class SyncState(val newState: CallUiState) : CallStateUpdateDecision
    data class ActivateCall(val effectiveCallId: String, val remoteVideo: Boolean) : CallStateUpdateDecision
}

/**
 * Maps native `CALL_STATE_UPDATE` signaling transitions cleanly so outgoing calls stay in
 * `DIALING` (`Calling…` -> `Ringing…`) and `CONNECTING` (`Connecting…`) until media connects.
 */
internal fun resolveNativeCallStateUpdate(
    current: CallUiState,
    callId: String,
    state: String,
    isVideo: Boolean
): CallStateUpdateDecision {
    if (current.phase == CallPhase.IDLE || current.phase == CallPhase.FAILED) {
        return CallStateUpdateDecision.Ignore
    }
    if (callId.isNotBlank() && current.callId.isNotBlank() && current.callId != callId) {
        return CallStateUpdateDecision.Ignore
    }

    val effectiveId = current.callId.ifBlank { callId }
    return when (state.trim().lowercase(Locale.US)) {
        "ringing" -> {
            if (current.direction == CallDirection.OUTGOING &&
                current.phase == CallPhase.DIALING &&
                !current.peerAccepted
            ) {
                CallStateUpdateDecision.SyncState(
                    current.copy(
                        callId = effectiveId,
                        peerRinging = true,
                        statusText = appString(R.string.call_ringing)
                    )
                )
            } else {
                CallStateUpdateDecision.Ignore
            }
        }
        "accepted" -> {
            when {
                current.direction == CallDirection.OUTGOING &&
                    (current.phase == CallPhase.DIALING || current.phase == CallPhase.CONNECTING) -> {
                    CallStateUpdateDecision.SyncState(
                        current.copy(
                            callId = effectiveId,
                            phase = CallPhase.CONNECTING,
                            peerAccepted = true,
                            statusText = appString(R.string.call_connecting)
                        )
                    )
                }
                current.direction == CallDirection.INCOMING && current.phase == CallPhase.CONNECTING -> {
                    CallStateUpdateDecision.SyncState(
                        current.copy(
                            callId = effectiveId,
                            peerAccepted = true
                        )
                    )
                }
                else -> CallStateUpdateDecision.Ignore
            }
        }
        "connecting" -> {
            if (current.phase == CallPhase.DIALING || current.phase == CallPhase.INCOMING_RINGING) {
                CallStateUpdateDecision.SyncState(
                    current.copy(
                        callId = effectiveId,
                        phase = CallPhase.CONNECTING,
                        statusText = appString(R.string.call_connecting)
                    )
                )
            } else {
                CallStateUpdateDecision.Ignore
            }
        }
        "connected", "active" -> {
            if (current.direction == CallDirection.INCOMING && current.phase == CallPhase.INCOMING_RINGING) {
                CallStateUpdateDecision.Ignore
            } else {
                CallStateUpdateDecision.ActivateCall(effectiveId, isVideo)
            }
        }
        else -> CallStateUpdateDecision.Ignore
    }
}

internal fun shouldShowCallAudioEmojiControls(
    phase: CallPhase,
    peerAccepted: Boolean
): Boolean = phase == CallPhase.ACTIVE && peerAccepted

internal fun normalizeCallPeerJid(rawJid: String): String {
    val clean = rawJid.trim().lowercase(Locale.US)
    if (clean.isEmpty()) return ""
    val atIdx = clean.indexOf('@')
    if (atIdx <= 0) return clean
    val userPart = clean.substring(0, atIdx).substringBefore(':')
    val serverPart = clean.substring(atIdx + 1)
    return "$userPart@$serverPart"
}

/**
 * Transitions an outgoing call from `Calling…` to `Ringing…` when the peer device acknowledges
 * the `<offer>` stanza via a delivery receipt (`<receipt><offer/></receipt>`) that doesn't match
 * a chat message, matching official WhatsApp behavior even when no `<preaccept>` stanza arrives.
 */
internal fun resolveOutgoingOfferReceiptToRinging(
    current: CallUiState,
    receiptPeerCandidates: Collection<String>
): CallUiState? {
    if (current.direction != CallDirection.OUTGOING) return null
    if (current.phase != CallPhase.DIALING || current.peerAccepted) return null
    if (current.peerRinging) return null
    val target = normalizeCallPeerJid(current.peerJid)
    if (target.isEmpty()) return null
    val matchesPeer = receiptPeerCandidates.any { candidate ->
        normalizeCallPeerJid(candidate) == target
    }
    return if (matchesPeer) current.copy(peerRinging = true, statusText = appString(R.string.call_ringing)) else null
}
