package com.wa.beastclient.core.calling

import android.content.Context
import android.net.Uri
import android.telecom.DisconnectCause
import android.util.Log
import androidx.core.telecom.CallAttributesCompat
import androidx.core.telecom.CallControlResult
import androidx.core.telecom.CallControlScope
import androidx.core.telecom.CallEndpointCompat
import androidx.core.telecom.CallsManager
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Bridges Wupp's VoIP call lifecycle with AndroidX Core-Telecom (`CallsManager`) so calls register
 * cleanly as self-managed VoIP calls, route audio through `CallEndpointCompat` (earpiece, speaker,
 * Bluetooth, wired headset), and respond to remote surfaces (headsets, Wear OS, Android Auto).
 *
 * All Telecom calls are guarded with `runCatching` so unsupported OEM devices fall back gracefully
 * to [CallAudioController]'s direct `AudioManager` routing.
 */
class TelecomCallCoordinator(
    context: Context,
    private val scope: CoroutineScope,
    private val onRemoteAnswer: (videoCall: Boolean) -> Unit,
    private val onRemoteDisconnect: () -> Unit,
    private val onEndpointsChanged: (available: Set<CallAudioRoute>, active: CallAudioRoute) -> Unit,
    private val onSessionActiveChanged: (active: Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val sessionSeq = AtomicLong(0L)

    @Volatile
    private var callsManager: CallsManager? = null

    @Volatile
    private var registered: Boolean = false

    @Volatile
    private var activeSessionId: Long = 0L

    @Volatile
    private var activeControlScope: CallControlScope? = null

    @Volatile
    private var disconnectSignal: CompletableDeferred<Int>? = null

    @Volatile
    private var locallyDisconnecting: Boolean = false

    @Volatile
    private var pendingAnswerCallType: Int? = null

    @Volatile
    private var pendingSetActive: Boolean = false

    @Volatile
    private var pendingDisconnectCause: Int? = null

    @Volatile
    private var latestEndpoints: List<CallEndpointCompat> = emptyList()

    @Volatile
    private var latestCurrentEndpoint: CallEndpointCompat? = null

    private var sessionJob: Job? = null

    @Synchronized
    fun registerApp(): Boolean {
        if (registered && callsManager != null) return true
        return runCatching {
            val manager = callsManager ?: CallsManager(appContext).also { callsManager = it }
            val capabilities =
                CallsManager.CAPABILITY_BASELINE or CallsManager.CAPABILITY_SUPPORTS_VIDEO_CALLING
            manager.registerAppWithTelecom(capabilities)
            registered = true
            true
        }.onFailure { err ->
            Log.w(TAG, "Core-Telecom registration unavailable on this device: ${err.message}")
            registered = false
        }.getOrDefault(false)
    }

    fun startCall(
        displayName: String,
        phoneDigits: String,
        peerJid: String,
        direction: CallDirection,
        isVideo: Boolean
    ) {
        disconnect(DisconnectCause.LOCAL)
        if (!registerApp()) return
        val manager = callsManager ?: return

        val mySessionId = sessionSeq.incrementAndGet()
        val signal = CompletableDeferred<Int>()
        activeSessionId = mySessionId
        disconnectSignal = signal
        locallyDisconnecting = false
        pendingAnswerCallType = null
        pendingSetActive = false
        pendingDisconnectCause = null
        latestEndpoints = emptyList()
        latestCurrentEndpoint = null

        val callAttributes = CallAttributesCompat(
            displayName = displayName.ifBlank { "Wupp Call" },
            address = Uri.parse(buildTelecomAddressString(phoneDigits, peerJid)),
            direction = if (direction == CallDirection.OUTGOING) {
                CallAttributesCompat.DIRECTION_OUTGOING
            } else {
                CallAttributesCompat.DIRECTION_INCOMING
            },
            callType = if (isVideo) {
                CallAttributesCompat.CALL_TYPE_VIDEO_CALL
            } else {
                CallAttributesCompat.CALL_TYPE_AUDIO_CALL
            },
            callCapabilities = CallAttributesCompat.SUPPORTS_SET_INACTIVE
        )

        sessionJob = scope.launch {
            runCatching {
                manager.addCall(
                    callAttributes = callAttributes,
                    onAnswer = { callType ->
                        if (activeSessionId == mySessionId) {
                            onRemoteAnswer(callType == CallAttributesCompat.CALL_TYPE_VIDEO_CALL)
                        }
                    },
                    onDisconnect = { _ ->
                        if (activeSessionId == mySessionId && !locallyDisconnecting) {
                            onRemoteDisconnect()
                        }
                        signal.complete(DisconnectCause.REMOTE)
                    },
                    onSetActive = {
                        // Wupp does not hold/resume calls separately; acknowledge cleanly.
                    },
                    onSetInactive = {
                        // Acknowledge cleanly within Telecom's 5-second transaction window.
                    }
                ) {
                    if (activeSessionId != mySessionId) {
                        launch { endTelecomCall(this@addCall, DisconnectCause.LOCAL) }
                        return@addCall
                    }

                    activeControlScope = this
                    onSessionActiveChanged(true)

                    val availJob = launch {
                        availableEndpoints.collect { endpoints ->
                            if (activeSessionId == mySessionId) {
                                latestEndpoints = endpoints
                                publishEndpoints()
                            }
                        }
                    }
                    val currentJob = launch {
                        currentCallEndpoint.collect { endpoint ->
                            if (activeSessionId == mySessionId) {
                                latestCurrentEndpoint = endpoint
                                publishEndpoints()
                            }
                        }
                    }

                    launch {
                        val queuedDisconnect = pendingDisconnectCause
                        if (queuedDisconnect != null) {
                            signal.complete(queuedDisconnect)
                        } else {
                            pendingAnswerCallType?.let { callType ->
                                pendingAnswerCallType = null
                                runCatching { answer(callType) }
                            }
                            if (pendingSetActive) {
                                pendingSetActive = false
                                runCatching { setActive() }
                            }
                        }

                        val causeCode = try {
                            signal.await()
                        } finally {
                            availJob.cancel()
                            currentJob.cancel()
                        }

                        endTelecomCall(this@addCall, causeCode)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Core-Telecom addCall fallback: ${err.message}")
            }

            if (activeSessionId == mySessionId) {
                activeControlScope = null
                disconnectSignal = null
                latestEndpoints = emptyList()
                latestCurrentEndpoint = null
                onSessionActiveChanged(false)
            }
        }
    }

    fun markAnswered(isVideo: Boolean) {
        val callType = if (isVideo) {
            CallAttributesCompat.CALL_TYPE_VIDEO_CALL
        } else {
            CallAttributesCompat.CALL_TYPE_AUDIO_CALL
        }
        val control = activeControlScope
        if (control == null) {
            pendingAnswerCallType = callType
            return
        }
        scope.launch {
            runCatching {
                val res = control.answer(callType)
                if (res is CallControlResult.Error) {
                    Log.w(TAG, "Core-Telecom answer() returned error: ${res.errorCode}")
                }
            }
        }
    }

    fun markActive() {
        val control = activeControlScope
        if (control == null) {
            pendingSetActive = true
            return
        }
        scope.launch {
            runCatching {
                val res = control.setActive()
                if (res is CallControlResult.Error) {
                    Log.w(TAG, "Core-Telecom setActive() returned error: ${res.errorCode}")
                }
            }
        }
    }

    /**
     * Requests a Telecom audio endpoint switch matching [route].
     * Returns `true` if a Telecom session + matching endpoint existed and the switch was dispatched,
     * or `false` if the caller should fall back to [CallAudioController.setAudioRoute].
     */
    fun requestAudioRoute(route: CallAudioRoute): Boolean {
        val control = activeControlScope ?: return false
        val targetType = mapRouteToTelecomEndpointType(route)
        val targetEndpoint = latestEndpoints.firstOrNull { it.type == targetType } ?: return false
        scope.launch {
            runCatching {
                val res = control.requestEndpointChange(targetEndpoint)
                if (res is CallControlResult.Error) {
                    Log.w(TAG, "Core-Telecom requestEndpointChange($route) error: ${res.errorCode}")
                }
            }
        }
        return true
    }

    fun disconnect(causeCode: Int) {
        locallyDisconnecting = true
        pendingDisconnectCause = causeCode
        disconnectSignal?.complete(causeCode)
    }

    /**
     * Ends the call in Android's call system. A call left there stays "ringing", and while a call
     * rings Android takes every volume press for itself, so the keys seem dead until Wupp
     * restarts. Android only takes four end reasons, so others are mapped first, and if Android
     * still refuses, it is ended again as a plain hang-up.
     */
    private suspend fun endTelecomCall(control: CallControlScope, causeCode: Int) {
        val code = telecomSafeDisconnectCode(causeCode)
        val result = runCatching { control.disconnect(DisconnectCause(code)) }
            .onFailure { Log.w(TAG, "Core-Telecom disconnect($code) failed: ${it.message}") }
            .getOrNull()
        if (result is CallControlResult.Success) return
        if (result is CallControlResult.Error) {
            Log.w(TAG, "Core-Telecom disconnect($code) returned error: ${result.errorCode}")
        }
        if (code != DisconnectCause.LOCAL) {
            runCatching { control.disconnect(DisconnectCause(DisconnectCause.LOCAL)) }
                .onFailure { Log.w(TAG, "Core-Telecom fallback disconnect failed: ${it.message}") }
        }
    }

    private fun publishEndpoints() {
        val available = latestEndpoints
            .mapNotNull { mapTelecomEndpointTypeToRoute(it.type) }
            .toMutableSet()
        val active = latestCurrentEndpoint
            ?.let { mapTelecomEndpointTypeToRoute(it.type) }
            ?: available.firstOrNull()
            ?: CallAudioRoute.EARPIECE
        available.add(active)
        onEndpointsChanged(available, active)
    }

    companion object {
        private const val TAG = "TelecomCallCoordinator"
    }
}

internal fun mapTelecomEndpointTypeToRoute(endpointType: Int): CallAudioRoute? = when (endpointType) {
    CallEndpointCompat.TYPE_EARPIECE -> CallAudioRoute.EARPIECE
    CallEndpointCompat.TYPE_SPEAKER -> CallAudioRoute.SPEAKER
    CallEndpointCompat.TYPE_BLUETOOTH -> CallAudioRoute.BLUETOOTH
    CallEndpointCompat.TYPE_WIRED_HEADSET -> CallAudioRoute.WIRED_HEADSET
    else -> null
}

internal fun mapRouteToTelecomEndpointType(route: CallAudioRoute): Int = when (route) {
    CallAudioRoute.EARPIECE -> CallEndpointCompat.TYPE_EARPIECE
    CallAudioRoute.SPEAKER -> CallEndpointCompat.TYPE_SPEAKER
    CallAudioRoute.BLUETOOTH -> CallEndpointCompat.TYPE_BLUETOOTH
    CallAudioRoute.WIRED_HEADSET -> CallEndpointCompat.TYPE_WIRED_HEADSET
}

internal fun buildTelecomAddressString(phoneDigits: String, peerJid: String): String {
    val cleanDigits = phoneDigits.filter { it.isDigit() }
    if (cleanDigits.isNotEmpty()) {
        return "tel:+$cleanDigits"
    }
    val rawHandle = peerJid.substringBefore("@").filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    val safeHandle = rawHandle.ifBlank { "peer" }
    return "sip:$safeHandle@wupp.local"
}

/**
 * The end reason Android's call system accepts for [code]. It only takes LOCAL, REMOTE, MISSED
 * and REJECTED; anything else makes the hang-up fail and leaves the call ringing in Android.
 * "Answered on your phone" and "busy" end on the other side, so they become REMOTE.
 */
internal fun telecomSafeDisconnectCode(code: Int): Int = when (code) {
    DisconnectCause.LOCAL, DisconnectCause.REMOTE, DisconnectCause.MISSED, DisconnectCause.REJECTED -> code
    DisconnectCause.ANSWERED_ELSEWHERE, DisconnectCause.BUSY -> DisconnectCause.REMOTE
    else -> DisconnectCause.LOCAL
}

internal fun resolveTelecomDisconnectCause(
    reason: String,
    wasAnswered: Boolean,
    wasIncoming: Boolean
): Int = when (reason.trim().lowercase()) {
    "rejected", "declined" -> DisconnectCause.REJECTED
    "busy" -> DisconnectCause.BUSY
    "missed", "timeout", "unanswered" -> DisconnectCause.MISSED
    "answered_elsewhere" -> DisconnectCause.ANSWERED_ELSEWHERE
    "error", "failed" -> DisconnectCause.ERROR
    "local" -> if (wasIncoming && !wasAnswered) DisconnectCause.REJECTED else DisconnectCause.LOCAL
    else -> DisconnectCause.REMOTE
}
