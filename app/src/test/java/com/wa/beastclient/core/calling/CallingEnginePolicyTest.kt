package com.wa.beastclient.core.calling

import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.CallPipTapAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallingEnginePolicyTest {
    @Test
    fun missingOrientationPreservesLastFrameAndExplicitZeroResetsIt() {
        assertEquals(270, resolveRemoteOrientation(270, -1))
        assertEquals(0, resolveRemoteOrientation(270, 0))
        assertEquals(90, resolveRemoteOrientation(0, 3))
    }

    @Test
    fun effectiveRemoteRotationProtectsAlreadyPortraitFramesFromQuarterTurnFlip() {
        assertEquals(
            0,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 480,
                videoHeight = 640,
                wireOrientationDegrees = 90
            )
        )
        assertEquals(
            270,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 640,
                videoHeight = 480,
                wireOrientationDegrees = 270
            )
        )
        assertEquals(
            90,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 480,
                videoHeight = 640,
                wireOrientationDegrees = 90,
                manualOffsetDegrees = 90
            )
        )
        // Double-signaled 90°/270° (both MediaFormat.KEY_ROTATION and RTP wire) must cancel out
        // instead of summing to 180° upside down (#370).
        assertEquals(
            0,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 640,
                videoHeight = 480,
                wireOrientationDegrees = 270,
                codecRotationDegrees = 270
            )
        )
        assertEquals(
            0,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 640,
                videoHeight = 480,
                wireOrientationDegrees = 90,
                codecRotationDegrees = 90
            )
        )
        // Codec-only rotation with wire=0 keeps extra Matrix rotation at 0.
        assertEquals(
            0,
            resolveEffectiveRemoteDisplayRotation(
                videoWidth = 640,
                videoHeight = 480,
                wireOrientationDegrees = 0,
                codecRotationDegrees = 270
            )
        )
    }

    @Test
    fun callPipTapActionParsesStorageKeysWithSwapLayoutDefault() {
        assertEquals(CallPipTapAction.SWAP_LAYOUT, CallPipTapAction.fromStorageKey(null))
        assertEquals(CallPipTapAction.SWAP_LAYOUT, CallPipTapAction.fromStorageKey("invalid"))
        assertEquals(CallPipTapAction.FLIP_CAMERA, CallPipTapAction.fromStorageKey("flip_camera"))
    }

    @Test
    fun diagnosticReportHeaderIncludesVersionAndDeviceMetadata() {
        val header = AppLogManager.formatDiagnosticReportHeader(
            versionName = "0.3.10-pre.6",
            versionCode = 10,
            manufacturer = "Realme",
            model = "RMX3660",
            androidRelease = "14",
            sdkInt = 34,
            abisCsv = "arm64-v8a",
            generatedAtFormatted = "2026-11-26 20:00:00.000"
        )
        assertTrue(header.contains("0.3.10-pre.6"))
        assertTrue(header.contains("Realme RMX3660"))
        assertTrue(header.contains("API 34"))
    }


    @Test
    fun extractDialablePhoneDigitsPrefersPnJidAndFallsBackPastLid() {
        assertEquals(
            "15551234567",
            extractDialablePhoneDigits("15551234567@s.whatsapp.net")
        )
        assertEquals(
            "923001234567",
            extractDialablePhoneDigits(
                primaryJid = "1234567890@lid",
                altJid = "923001234567:2@s.whatsapp.net"
            )
        )
        assertEquals(
            "447911123456",
            extractDialablePhoneDigits(
                primaryJid = "1234567890@lid",
                resolvedPhone = "+44 7911 123456"
            )
        )
        assertEquals(
            "",
            extractDialablePhoneDigits(primaryJid = "987654321012345@lid")
        )
        assertEquals(
            "",
            extractDialablePhoneDigits(primaryJid = "120363012345678901@g.us")
        )
    }

    @Test
    fun isColdCallBlockedProtectsUnsavedZeroHistoryDirectChats() {
        assertTrue(isColdCallBlocked(isSavedContact = false, messageCount = 0, isGroup = false))
        assertFalse(isColdCallBlocked(isSavedContact = true, messageCount = 0, isGroup = false))
        assertFalse(isColdCallBlocked(isSavedContact = false, messageCount = 1, isGroup = false))
        assertFalse(isColdCallBlocked(isSavedContact = false, messageCount = 0, isGroup = true))
    }

    @Test
    fun formatCallTimerFormatsMinutesAndHoursCleanly() {
        assertEquals("00:00", formatCallTimer(-5))
        assertEquals("00:00", formatCallTimer(0))
        assertEquals("01:05", formatCallTimer(65))
        assertEquals("1:01:01", formatCallTimer(3661))
    }

    @Test
    fun callBackendModeParsesStorageKeysWithNativeVoipDefault() {
        assertEquals(CallBackendMode.ALWAYS_READY, CallBackendMode.fromStorageKey(null))
        assertEquals(CallBackendMode.ALWAYS_READY, CallBackendMode.fromStorageKey("unknown"))
        assertEquals(CallBackendMode.OFF, CallBackendMode.fromStorageKey("off"))
        assertEquals(CallBackendMode.SMART_WARM, CallBackendMode.fromStorageKey("SMART_WARM"))
        assertEquals(CallBackendMode.ALWAYS_READY, CallBackendMode.fromStorageKey("always_ready"))
        assertTrue(CallBackendMode.ALWAYS_READY.title.contains("Recommended"))
    }

    @Test
    fun shouldDismissCallFromGoSignalMatchesCallIdCorrectly() {
        val idle = CallUiState(phase = CallPhase.IDLE, callId = "call-1")
        assertFalse(shouldDismissCallFromGoSignal(idle, "call-1"))

        val ringing = CallUiState(phase = CallPhase.INCOMING_RINGING, callId = "call-42")
        assertTrue(shouldDismissCallFromGoSignal(ringing, "call-42"))
        assertFalse(shouldDismissCallFromGoSignal(ringing, "call-99"))
        assertTrue(shouldDismissCallFromGoSignal(ringing, ""))
        assertTrue(shouldDismissCallFromGoSignal(ringing.copy(callId = ""), "call-99"))
    }

    @Test
    fun whatsappOrientationQuarterTurnsMapsToClockwiseDisplayDegrees() {
        assertEquals(0, whatsappOrientationToClockwiseDegrees(0))
        assertEquals(270, whatsappOrientationToClockwiseDegrees(1))
        assertEquals(180, whatsappOrientationToClockwiseDegrees(2))
        assertEquals(90, whatsappOrientationToClockwiseDegrees(3))
        assertEquals(270, whatsappOrientationToClockwiseDegrees(5))
    }

    @Test
    fun outgoingCallProgressesCallingToRingingToConnectingBeforeTimerStarts() {
        val dialing = CallUiState(
            phase = CallPhase.DIALING,
            callId = "",
            direction = CallDirection.OUTGOING,
            statusText = "Calling…"
        )

        val ringingDecision = resolveNativeCallStateUpdate(dialing, callId = "call-out-1", state = "ringing", isVideo = false)
        assertTrue(ringingDecision is CallStateUpdateDecision.SyncState)
        val ringingState = (ringingDecision as CallStateUpdateDecision.SyncState).newState
        assertEquals(CallPhase.DIALING, ringingState.phase)
        assertEquals("call-out-1", ringingState.callId)
        assertEquals("Ringing…", ringingState.statusText)
        assertEquals(0L, ringingState.connectedAtEpochMs)
        assertEquals(0, ringingState.durationSec)
        assertFalse(ringingState.peerAccepted)

        // Mismatched callId updates must be ignored cleanly.
        assertEquals(
            CallStateUpdateDecision.Ignore,
            resolveNativeCallStateUpdate(ringingState, callId = "other-call", state = "accepted", isVideo = false)
        )

        // Peer answering puts outgoing call into Connecting… before MediaConnected activates the timer.
        val acceptedDecision = resolveNativeCallStateUpdate(ringingState, callId = "call-out-1", state = "accepted", isVideo = false)
        assertTrue(acceptedDecision is CallStateUpdateDecision.SyncState)
        val connectingState = (acceptedDecision as CallStateUpdateDecision.SyncState).newState
        assertEquals(CallPhase.CONNECTING, connectingState.phase)
        assertEquals("Connecting…", connectingState.statusText)
        assertTrue(connectingState.peerAccepted)
        assertEquals(0, connectingState.durationSec)

        // Duplicate PreAccept after peer already accepted must not revert Connecting… back to Ringing…
        assertEquals(
            CallStateUpdateDecision.Ignore,
            resolveNativeCallStateUpdate(connectingState, callId = "call-out-1", state = "ringing", isVideo = false)
        )

        val connectedDecision = resolveNativeCallStateUpdate(connectingState, callId = "call-out-1", state = "connected", isVideo = true)
        assertEquals(
            CallStateUpdateDecision.ActivateCall(effectiveCallId = "call-out-1", remoteVideo = true),
            connectedDecision
        )
    }

    @Test
    fun incomingRingingCallIgnoresConnectedAndRingingUntilAnswered() {
        val incoming = CallUiState(
            phase = CallPhase.INCOMING_RINGING,
            callId = "call-in-1",
            direction = CallDirection.INCOMING,
            statusText = "Incoming voice call…"
        )
        assertEquals(
            CallStateUpdateDecision.Ignore,
            resolveNativeCallStateUpdate(incoming, callId = "call-in-1", state = "ringing", isVideo = false)
        )
        assertEquals(
            CallStateUpdateDecision.Ignore,
            resolveNativeCallStateUpdate(incoming, callId = "call-in-1", state = "connected", isVideo = false)
        )

        val answering = incoming.copy(phase = CallPhase.CONNECTING, statusText = "Connecting…")
        assertEquals(
            CallStateUpdateDecision.ActivateCall(effectiveCallId = "call-in-1", remoteVideo = false),
            resolveNativeCallStateUpdate(answering, callId = "call-in-1", state = "connected", isVideo = false)
        )
    }

    @Test
    fun shouldRingLocallyForIncomingCallSuppressesOnlyWhenEnabledAndOfficialInstalled() {
        assertTrue(shouldRingLocallyForIncomingCall(suppressWhenOfficialInstalled = false, officialAppInstalled = false))
        assertTrue(shouldRingLocallyForIncomingCall(suppressWhenOfficialInstalled = false, officialAppInstalled = true))
        assertTrue(shouldRingLocallyForIncomingCall(suppressWhenOfficialInstalled = true, officialAppInstalled = false))
        assertFalse(shouldRingLocallyForIncomingCall(suppressWhenOfficialInstalled = true, officialAppInstalled = true))
    }

    @Test
    fun resolveIncomingAntiCallActionHonorsAllModesForSavedAndUnknownCallers() {
        assertEquals(
            IncomingCallPolicyAction.ALLOW,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.OFF, isSavedContact = false)
        )
        assertEquals(
            IncomingCallPolicyAction.SILENCE,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.SILENCE_UNSAVED, isSavedContact = false)
        )
        assertEquals(
            IncomingCallPolicyAction.ALLOW,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.SILENCE_UNSAVED, isSavedContact = true)
        )
        assertEquals(
            com.wa.beastclient.domain.stealth.AntiCallMode.SILENCE_UNSAVED,
            com.wa.beastclient.domain.stealth.AntiCallMode.fromStorageKey("SILENCE_UNSAVED")
        )
        assertEquals(
            IncomingCallPolicyAction.SILENCE,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.SILENCE_ALL, isSavedContact = true)
        )
        assertEquals(
            IncomingCallPolicyAction.REJECT,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.REJECT_ALL, isSavedContact = true)
        )
        assertEquals(
            IncomingCallPolicyAction.REJECT,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.REJECT_UNSAVED, isSavedContact = false)
        )
        assertEquals(
            IncomingCallPolicyAction.ALLOW,
            resolveIncomingAntiCallAction(com.wa.beastclient.domain.stealth.AntiCallMode.REJECT_UNSAVED, isSavedContact = true)
        )
    }

    @Test
    fun shouldPromptOfficialCallCoexistenceRequiresInstalledOfficialAndUnresolvedChoice() {
        assertTrue(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                officialAppInstalled = true,
                officialMuteConfirmed = false,
                suppressWhenOfficialInstalled = false
            )
        )
        assertFalse(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                officialAppInstalled = false,
                officialMuteConfirmed = false,
                suppressWhenOfficialInstalled = false
            )
        )
        assertFalse(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = false,
                isAppLocked = false,
                alreadyPrompted = false,
                officialAppInstalled = true,
                officialMuteConfirmed = false,
                suppressWhenOfficialInstalled = false
            )
        )
        assertFalse(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                officialAppInstalled = true,
                officialMuteConfirmed = true,
                suppressWhenOfficialInstalled = false
            )
        )
        assertFalse(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                officialAppInstalled = true,
                officialMuteConfirmed = false,
                suppressWhenOfficialInstalled = true
            )
        )
        assertFalse(
            shouldPromptOfficialCallCoexistence(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = true,
                officialAppInstalled = true,
                officialMuteConfirmed = false,
                suppressWhenOfficialInstalled = false
            )
        )
    }

    @Test
    fun resolveIncomingCallTargetChatJidPrefersGroupJidForGroupCalls() {
        val groupJid = "120363012345678901@g.us"
        val callerJid = "923001112233@s.whatsapp.net"

        assertEquals(
            groupJid,
            resolveIncomingCallTargetChatJid(
                chatJid = groupJid,
                callerJid = callerJid,
                fromJid = callerJid,
                isGroup = true
            )
        )
        assertEquals(
            groupJid,
            resolveIncomingCallTargetChatJid(
                chatJid = groupJid,
                callerJid = callerJid,
                fromJid = callerJid,
                isGroup = false
            )
        )
        assertEquals(
            callerJid,
            resolveIncomingCallTargetChatJid(
                chatJid = "",
                callerJid = callerJid,
                fromJid = callerJid,
                isGroup = false
            )
        )
    }

    @Test
    fun shouldPersistLocalCallLogBlocksGroupCallFallbackIntoOneToOneDm() {
        assertTrue(shouldPersistLocalCallLog("120363012345678901@g.us", isGroup = true))
        assertFalse(shouldPersistLocalCallLog("923001112233@s.whatsapp.net", isGroup = true))
        assertTrue(shouldPersistLocalCallLog("923001112233@s.whatsapp.net", isGroup = false))
        assertFalse(shouldPersistLocalCallLog("", isGroup = false))
    }

    @Test
    fun resolveCameraRelayTransformAvoidsDoubleRotationWhenStMatrixIncludesSensorTurn() {
        // Simulated SurfaceTexture matrix with 90/270 sensor turn already baked in (m00=0, m10=1, m01=1, m11=0)
        val rotatedSt = FloatArray(16).apply {
            this[1] = 1f
            this[4] = 1f
            this[10] = 1f
            this[15] = 1f
        }
        val portrait = resolveCameraRelayTransform(
            camWidth = 640,
            camHeight = 480,
            sensorDeg = 270,
            displayDeg = 0,
            isFrontCamera = true,
            stMatrix = rotatedSt
        )
        assertEquals(0, portrait.cwRotationDeg)
        assertEquals(480, portrait.effectiveSourceWidth)
        assertEquals(640, portrait.effectiveSourceHeight)

        val landscape90 = resolveCameraRelayTransform(
            camWidth = 640,
            camHeight = 480,
            sensorDeg = 270,
            displayDeg = 90,
            isFrontCamera = true,
            stMatrix = rotatedSt
        )
        assertEquals(270, landscape90.cwRotationDeg)
        assertEquals(480, landscape90.effectiveSourceWidth)
        assertEquals(640, landscape90.effectiveSourceHeight)
    }

    @Test
    fun resolveCameraRelayTransformAppliesSensorRotationWhenStMatrixIsUnrotated() {
        // Simulated identity/Y-flipped SurfaceTexture matrix without quarter turn (m00=1, m11=-1)
        val unrotatedSt = FloatArray(16).apply {
            this[0] = 1f
            this[5] = -1f
            this[10] = 1f
            this[15] = 1f
        }
        val frontPortrait = resolveCameraRelayTransform(
            camWidth = 640,
            camHeight = 480,
            sensorDeg = 270,
            displayDeg = 0,
            isFrontCamera = true,
            stMatrix = unrotatedSt
        )
        assertEquals(270, frontPortrait.cwRotationDeg)
        assertEquals(640, frontPortrait.effectiveSourceWidth)
        assertEquals(480, frontPortrait.effectiveSourceHeight)

        val backPortrait = resolveCameraRelayTransform(
            camWidth = 640,
            camHeight = 480,
            sensorDeg = 90,
            displayDeg = 0,
            isFrontCamera = false,
            stMatrix = unrotatedSt
        )
        assertEquals(90, backPortrait.cwRotationDeg)
        assertEquals(640, backPortrait.effectiveSourceWidth)
        assertEquals(480, backPortrait.effectiveSourceHeight)
    }

    @Test
    fun outgoingCallCanStartFromIdleOrFailedButNotActivePhases() {
        assertTrue(isCallStartAllowed(CallPhase.IDLE))
        assertTrue(isCallStartAllowed(CallPhase.FAILED))
        assertFalse(isCallStartAllowed(CallPhase.DIALING))
        assertFalse(isCallStartAllowed(CallPhase.INCOMING_RINGING))
        assertFalse(isCallStartAllowed(CallPhase.CONNECTING))
        assertFalse(isCallStartAllowed(CallPhase.ACTIVE))
        assertFalse(isCallStartAllowed(CallPhase.ENDING))
    }

    @Test
    fun foregroundServiceTypeFallbackLadderDowngradesCameraThenMicThenPhoneCallToZero() {
        val phoneBit = 4
        val micBit = 128
        val camBit = 64
        val allBits = phoneBit or micBit or camBit
        val ladder = buildForegroundServiceTypeFallbackLadder(
            desiredMask = allBits,
            phoneCallBit = phoneBit,
            micBit = micBit,
            cameraBit = camBit
        )
        assertEquals(listOf(allBits, phoneBit or micBit, phoneBit, 0), ladder)
        assertEquals(listOf(0), buildForegroundServiceTypeFallbackLadder(0, 0, 0, 0))
    }

    @Test
    fun metaAiAndSystemEndpointsAreBlockedFromCalling() {
        assertTrue(isMetaAiCallBlocked("13135550002@s.whatsapp.net"))
        assertTrue(isMetaAiCallBlocked("13135550002@lid"))
        assertTrue(isMetaAiCallBlocked("123456@bot"))
        assertTrue(isMetaAiCallBlocked("1203630123456@newsletter"))
        assertTrue(isMetaAiCallBlocked("status@broadcast"))
        assertFalse(isMetaAiCallBlocked("923001112233@s.whatsapp.net"))
        assertFalse(isMetaAiCallBlocked("120363012345678901@g.us"))
    }

    @Test
    fun localPreviewIsFullScreenUntilRemoteVideoArrivesOrWhenSwapped() {
        assertFalse(shouldShowLocalPreviewAsPip(hasRemoteVideo = false, effectiveSwapped = false))
        assertFalse(shouldShowLocalPreviewAsPip(hasRemoteVideo = false, effectiveSwapped = true))
        assertTrue(shouldShowLocalPreviewAsPip(hasRemoteVideo = true, effectiveSwapped = false))
        assertFalse(shouldShowLocalPreviewAsPip(hasRemoteVideo = true, effectiveSwapped = true))
    }

    @Test
    fun draggablePipSnapsToAllFourSafeCornersAndClampsWithinBounds() {
        val w = 1080f
        val h = 2400f
        val cw = 324f
        val ch = 486f
        val side = 48f
        val top = 260f
        val bottom = 420f

        assertEquals(
            48f to 260f,
            com.wa.beastclient.ui.calling.resolvePipCornerOffsetPx(
                com.wa.beastclient.ui.calling.CallPipCorner.TOP_START, w, h, cw, ch, side, side, top, bottom
            )
        )
        assertEquals(
            708f to 260f,
            com.wa.beastclient.ui.calling.resolvePipCornerOffsetPx(
                com.wa.beastclient.ui.calling.CallPipCorner.TOP_END, w, h, cw, ch, side, side, top, bottom
            )
        )
        assertEquals(
            48f to 1494f,
            com.wa.beastclient.ui.calling.resolvePipCornerOffsetPx(
                com.wa.beastclient.ui.calling.CallPipCorner.BOTTOM_START, w, h, cw, ch, side, side, top, bottom
            )
        )
        assertEquals(
            708f to 1494f,
            com.wa.beastclient.ui.calling.resolvePipCornerOffsetPx(
                com.wa.beastclient.ui.calling.CallPipCorner.BOTTOM_END, w, h, cw, ch, side, side, top, bottom
            )
        )

        // Clamping keeps dragged PiP inside safe viewport
        assertEquals(
            48f to 260f,
            com.wa.beastclient.ui.calling.clampPipOffsetPx(-500f, -200f, w, h, cw, ch, side, side, top, bottom)
        )
        assertEquals(
            708f to 1494f,
            com.wa.beastclient.ui.calling.clampPipOffsetPx(2000f, 3000f, w, h, cw, ch, side, side, top, bottom)
        )

        // Nearest corner resolves cleanly for all four quadrants
        assertEquals(
            com.wa.beastclient.ui.calling.CallPipCorner.TOP_START,
            com.wa.beastclient.ui.calling.resolveNearestPipCorner(100f, 300f, w, h, cw, ch, side, side, top, bottom)
        )
        assertEquals(
            com.wa.beastclient.ui.calling.CallPipCorner.TOP_END,
            com.wa.beastclient.ui.calling.resolveNearestPipCorner(650f, 320f, w, h, cw, ch, side, side, top, bottom)
        )
        assertEquals(
            com.wa.beastclient.ui.calling.CallPipCorner.BOTTOM_START,
            com.wa.beastclient.ui.calling.resolveNearestPipCorner(90f, 1300f, w, h, cw, ch, side, side, top, bottom)
        )
        assertEquals(
            com.wa.beastclient.ui.calling.CallPipCorner.BOTTOM_END,
            com.wa.beastclient.ui.calling.resolveNearestPipCorner(680f, 1400f, w, h, cw, ch, side, side, top, bottom)
        )
    }

    @Test
    fun audioEmojiControlsAppearOnlyAfterBothPeersAreActiveInCall() {
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.IDLE, peerAccepted = false))
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.DIALING, peerAccepted = false))
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.INCOMING_RINGING, peerAccepted = false))
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.CONNECTING, peerAccepted = true))
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.ACTIVE, peerAccepted = false))
        assertFalse(shouldShowCallAudioEmojiControls(CallPhase.ENDING, peerAccepted = true))
        assertTrue(shouldShowCallAudioEmojiControls(CallPhase.ACTIVE, peerAccepted = true))
    }

    @Test
    fun soundboardInjectorFeedsIndependentRemoteAndLocalStreamsUntilBothFinish() {
        val injector = CallSoundboardInjector()
        var completedId: String? = null
        val clip = shortArrayOf(1000, -1000, 500, -500)

        injector.playClip("fbi", clip) { completedId = it }
        assertTrue(injector.hasPendingLocalMonitor())

        val uplink = ShortArray(4) { 0 }
        injector.mixIntoRemoteUplink(uplink, uplink.size)
        assertTrue(uplink[0] > 800)
        assertEquals(null, completedId)
        assertTrue(injector.hasPendingLocalMonitor())

        val playout = ShortArray(4) { 0 }
        injector.mixIntoLocalPlayout(playout, playout.size)
        assertTrue(playout[0] in 600..750)
        assertEquals("fbi", completedId)
        assertFalse(injector.hasPendingLocalMonitor())
    }

    @Test
    fun soundboardInjectorPullRemoteUplinkEffectExtractsOverlayAndCompletesCleanly() {
        val injector = CallSoundboardInjector()
        val overlay = ShortArray(4) { 99 }
        assertFalse(injector.pullRemoteUplinkEffect(overlay, overlay.size))

        var completedId: String? = null
        val clip = shortArrayOf(1200, -1200, 600)
        injector.playClip("rimshot", clip) { completedId = it }

        assertTrue(injector.pullRemoteUplinkEffect(overlay, overlay.size))
        assertEquals(listOf<Short>(1200, -1200, 600, 0), overlay.toList())
        assertEquals(null, completedId)
        assertFalse(injector.pullRemoteUplinkEffect(overlay, overlay.size))

        val playout = ShortArray(4) { 0 }
        injector.mixIntoLocalPlayout(playout, playout.size)
        assertEquals("rimshot", completedId)
        assertFalse(injector.hasPendingLocalMonitor())
    }

    @Test
    fun deviceEligibilityForDeepFilterRequires64BitAndSufficientRamAndCores() {
        val gb = 1024L * 1024L * 1024L
        assertTrue(isDeviceEligibleForDeepFilterSpecs(true, cpuCores = 8, totalRamBytes = 6 * gb, isLowRam = false))
        assertTrue(isDeviceEligibleForDeepFilterSpecs(true, cpuCores = 6, totalRamBytes = 4 * gb, isLowRam = false))
        assertFalse(isDeviceEligibleForDeepFilterSpecs(false, cpuCores = 8, totalRamBytes = 8 * gb, isLowRam = false))
        assertFalse(isDeviceEligibleForDeepFilterSpecs(true, cpuCores = 4, totalRamBytes = 6 * gb, isLowRam = false))
        assertFalse(isDeviceEligibleForDeepFilterSpecs(true, cpuCores = 8, totalRamBytes = 3 * gb, isLowRam = false))
        assertFalse(isDeviceEligibleForDeepFilterSpecs(true, cpuCores = 8, totalRamBytes = 6 * gb, isLowRam = true))
    }

    @Test
    fun resolveNoiseSuppressionPlanSelectsBestEngineAndFallsBackCleanly() {
        val model = "/data/user/0/app/files/audio_models/DeepFilterNet3_onnx.tar.gz"

        // AUTO picks DeepFilterNet3 on eligible devices once downloaded, otherwise RNNoise
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_DEEPFILTER, model),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.AUTO, deviceEligible = true, nativeSupported = true, modelFilePath = model)
        )
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.AUTO, deviceEligible = true, nativeSupported = true, modelFilePath = null)
        )
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.AUTO, deviceEligible = false, nativeSupported = true, modelFilePath = model)
        )

        // Explicit modes
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.RNNOISE, deviceEligible = true, nativeSupported = true, modelFilePath = model)
        )
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_WEBRTC_STANDARD, null),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.WEBRTC_STANDARD, deviceEligible = true, nativeSupported = true, modelFilePath = model)
        )
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_DEEPFILTER, model),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.DEEPFILTER, deviceEligible = false, nativeSupported = true, modelFilePath = model)
        )
        assertEquals(
            ResolvedNoiseSuppression(NS_ENGINE_RNNOISE, null),
            resolveNoiseSuppressionPlan(CallNoiseSuppressionMode.DEEPFILTER, deviceEligible = true, nativeSupported = false, modelFilePath = model)
        )
    }

    @Test
    fun adaptiveVideoBitrateControllerStepsDownOnCongestionAndRecoversSmoothly() {
        val abr = AdaptiveVideoBitrateController(maxBitrateBps = 1_000_000, minBitrateBps = 200_000)

        // Baseline sample initializes deltas without changing bitrate
        assertEquals(null, abr.evaluate(nowMs = 1_000L, peerKeyframeRequests = 0, audioConcealed = 0, audioDelivered = 100, videoDropsSinceLast = 0))
        assertEquals(1_000_000, abr.currentBitrateBps)

        // Severe congestion (3 peer keyframe requests) -> ~30% multiplicative step-down to 700 kbps
        val afterSevere = abr.evaluate(nowMs = 3_500L, peerKeyframeRequests = 3, audioConcealed = 2, audioDelivered = 200, videoDropsSinceLast = 0)
        assertEquals(700_000, afterSevere)

        // Moderate congestion (high audio PLC loss >= 8%) -> ~22% step-down to ~550 kbps
        val afterLoss = abr.evaluate(nowMs = 6_500L, peerKeyframeRequests = 3, audioConcealed = 14, audioDelivered = 300, videoDropsSinceLast = 0)
        assertEquals(550_000, afterLoss)

        // Repeated drops floor cleanly at 200 kbps (never dies)
        var t = 9_500L
        repeat(8) {
            abr.evaluate(nowMs = t, peerKeyframeRequests = 3, audioConcealed = 14, audioDelivered = 400, videoDropsSinceLast = 4)
            t += 2_500L
        }
        assertEquals(200_000, abr.currentBitrateBps)

        // Clean windows: holds for first 4s, then climbs smoothly after 6s+ clean streak
        assertEquals(null, abr.evaluate(nowMs = t, peerKeyframeRequests = 3, audioConcealed = 14, audioDelivered = 500, videoDropsSinceLast = 0))
        t += 2_000L
        assertEquals(null, abr.evaluate(nowMs = t, peerKeyframeRequests = 3, audioConcealed = 14, audioDelivered = 600, videoDropsSinceLast = 0))
        t += 2_500L
        val recovered = abr.evaluate(nowMs = t, peerKeyframeRequests = 3, audioConcealed = 14, audioDelivered = 700, videoDropsSinceLast = 0)
        assertEquals(280_000, recovered)
    }

    @Test
    fun computeVoipBufferBytesBalancesLowLatencyAndHalMinimum() {
        val frameBytes = 960 * 2 // 60 ms @ 16 kHz mono PCM16 = 1920 bytes
        // Small HAL minimum -> tight 80 ms target (2560 bytes) instead of 120 ms (3840)
        assertEquals(2560, computeVoipBufferBytes(minBufBytes = 1280, frameBytes = frameBytes))
        // Larger HAL minimum -> always honor device minimum to prevent underruns
        assertEquals(4096, computeVoipBufferBytes(minBufBytes = 4096, frameBytes = frameBytes))
        // Negative/error minBufBytes -> safely falls back to 80 ms target
        assertEquals(2560, computeVoipBufferBytes(minBufBytes = -2, frameBytes = frameBytes))
    }

    @Test
    fun parsePcm16MonoWavDecodesValidRiffDataChunk() {
        val pcmBytes = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            40, 0, 0, 0,
            'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
            'f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte(),
            16, 0, 0, 0,
            1, 0, 1, 0,
            0x80.toByte(), 0x3E, 0, 0,
            0, 0x7D, 0, 0,
            2, 0, 16, 0,
            'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
            4, 0, 0, 0,
            0xE8.toByte(), 0x03, // 1000
            0x18, 0xFC.toByte()  // -1000
        )
        val decoded = parsePcm16MonoWav(pcmBytes)
        assertEquals(listOf<Short>(1000, -1000), decoded.toList())
    }

    @Test
    fun outgoingOfferDeliveryReceiptTransitionsCallingToRingingCleanly() {
        val dialing = CallUiState(
            phase = CallPhase.DIALING,
            callId = "call-out-2",
            peerJid = "923356389511@s.whatsapp.net",
            direction = CallDirection.OUTGOING,
            statusText = "Calling…"
        )
        // Other contact's receipt must not affect the current call.
        assertEquals(
            null,
            resolveOutgoingOfferReceiptToRinging(dialing, listOf("123456@s.whatsapp.net"))
        )
        // Device-qualified or LID alias matching the active peer advances Calling… -> Ringing….
        val ringing = resolveOutgoingOfferReceiptToRinging(
            dialing,
            listOf("923356389511:0@s.whatsapp.net")
        )
        assertEquals("Ringing…", ringing?.statusText)
        assertEquals(CallPhase.DIALING, ringing?.phase)
        // Already accepted/connected call must never revert back to Ringing….
        assertEquals(
            null,
            resolveOutgoingOfferReceiptToRinging(
                dialing.copy(phase = CallPhase.ACTIVE, peerAccepted = true, statusText = "00:02"),
                listOf("923356389511@s.whatsapp.net")
            )
        )
    }
}
