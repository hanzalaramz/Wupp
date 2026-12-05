package com.wa.beastclient.core

import com.wa.beastclient.core.calling.CallDirection
import com.wa.beastclient.core.calling.CallPhase
import com.wa.beastclient.core.calling.CallUiState
import com.wa.beastclient.core.calling.shouldPlayOutgoingRingback
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.domain.stealth.GhostProfiles
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.ui.HomeFilterChip
import com.wa.beastclient.ui.applyLocalPins
import com.wa.beastclient.ui.components.CropFrame
import com.wa.beastclient.ui.components.calendarDaysAgo
import com.wa.beastclient.ui.components.defaultCropFrame
import com.wa.beastclient.ui.components.moveCropFrame
import com.wa.beastclient.ui.components.resizeCropFrame
import com.wa.beastclient.ui.filterHomeThreads
import com.wa.beastclient.ui.isLocalPin
import com.wa.beastclient.ui.multiSendGapMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.math.abs
import kotlin.random.Random

class IssueSweep3Test {

    // #315 ghost profiles

    @Test
    fun ghostProfilesRememberEachSide() {
        val start = GlobalStealthConfig(
            ghostPresence = true,
            hideReadReceipts = true,
            hidePlayedReceipts = true,
            hideTypingRecording = true,
            ghostOutboundGuardPrompt = false
        )
        val visible = GhostProfiles.switch(start)
        assertTrue(visible.ghostProfileVisibleActive)
        assertFalse(visible.ghostPresence)
        assertFalse(visible.hideReadReceipts)

        // Tweak the Visible side, then flip back and forth: both sides keep their own settings.
        val tweaked = visible.copy(hideTypingRecording = true)
        val ghostAgain = GhostProfiles.switch(tweaked)
        assertFalse(ghostAgain.ghostProfileVisibleActive)
        assertEquals(GhostProfiles.maskOf(start), GhostProfiles.maskOf(ghostAgain))
        val visibleAgain = GhostProfiles.switch(ghostAgain)
        assertTrue(visibleAgain.hideTypingRecording)
        assertFalse(visibleAgain.ghostPresence)
    }

    @Test
    fun localPinsSurviveSaveAndLoad() {
        val pins = mapOf("1@s.whatsapp.net" to 100L, "2@g.us" to 200L)
        assertEquals(pins, GhostProfiles.decodeLocalPins(GhostProfiles.encodeLocalPins(pins)))
        assertTrue(GhostProfiles.decodeLocalPins("").isEmpty())
        assertTrue(GhostProfiles.decodeLocalPins("garbage").isEmpty())
    }

    // #352 Wupp-only pins

    @Test
    fun localPinsSortBelowWhatsAppPins() {
        val chats = listOf(
            ChatEntity(jid = "a@s.whatsapp.net", name = "A", lastMessagePreview = "x", lastMessageTimestamp = 900),
            ChatEntity(jid = "b@s.whatsapp.net", name = "B", lastMessagePreview = "x", lastMessageTimestamp = 100, isPinned = true, pinOrder = 1_700_000_000_000L),
            ChatEntity(jid = "c@s.whatsapp.net", name = "C", lastMessagePreview = "x", lastMessageTimestamp = 50),
            ChatEntity(jid = "d@s.whatsapp.net", name = "D", lastMessagePreview = "x", lastMessageTimestamp = 60)
        )
        val pinned = applyLocalPins(chats, mapOf("c@s.whatsapp.net" to 1_000L, "d@s.whatsapp.net" to 2_000L))
        val order = filterHomeThreads(pinned, HomeFilterChip.ALL, "", hideLocked = false).map { it.jid }
        assertEquals(listOf("b@s.whatsapp.net", "d@s.whatsapp.net", "c@s.whatsapp.net", "a@s.whatsapp.net"), order)
        assertTrue(pinned.first { it.jid == "c@s.whatsapp.net" }.isLocalPin())
        assertFalse(pinned.first { it.jid == "b@s.whatsapp.net" }.isLocalPin())
    }

    // #348 crop

    @Test
    fun cropFrameKeepsShapeAndStaysInside() {
        val square = defaultCropFrame(imageAspect = 2f, ratio = 1f)
        assertEquals(0.5f, square.width, 0.001f)
        assertEquals(1f, square.height, 0.001f)

        val resized = resizeCropFrame(CropFrame(0.25f, 0f, 0.75f, 1f), corner = 3, x = 0.6f, y = 0.4f, ratio = 1f, imageAspect = 2f)
        // Pixel shape stays square: width * imageAspect == height.
        assertEquals(resized.width * 2f, resized.height, 0.001f)
        assertTrue(resized.left >= 0f && resized.right <= 1f && resized.top >= 0f && resized.bottom <= 1f)

        val free = resizeCropFrame(CropFrame(0f, 0f, 1f, 1f), corner = 0, x = 0.99f, y = 0.99f, ratio = null, imageAspect = 1f)
        assertTrue(free.width >= 0.08f - 0.0001f && free.height >= 0.08f - 0.0001f)

        val moved = moveCropFrame(CropFrame(0.5f, 0.5f, 0.9f, 0.9f), dx = 0.5f, dy = -1f)
        assertEquals(1f, moved.right, 0.001f)
        assertEquals(0f, moved.top, 0.001f)
    }

    // #200 last seen

    @Test
    fun lastSeenDaysUseTheCalendar() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = 1_767_268_800_000L // 2026-01-01 12:00 UTC
        assertEquals(0, calendarDaysAgo(now - 60_000L, now, utc))
        assertEquals(1, calendarDaysAgo(now - 13 * 3_600_000L, now, utc)) // 23:00 the day before
        assertEquals(3, calendarDaysAgo(now - 3 * 86_400_000L, now, utc))
        assertEquals(0, calendarDaysAgo(now + 120_000L, now, utc))
    }

    // #346 ringback

    @Test
    fun ringbackOnlyWhileTheOtherPhoneRings() {
        val ringing = CallUiState(phase = CallPhase.DIALING, direction = CallDirection.OUTGOING, peerRinging = true, statusText = "Ringing…")
        assertTrue(shouldPlayOutgoingRingback(ringing))
        assertFalse(shouldPlayOutgoingRingback(ringing.copy(peerRinging = false, statusText = "Calling…")))
        assertFalse(shouldPlayOutgoingRingback(ringing.copy(peerAccepted = true)))
        assertFalse(shouldPlayOutgoingRingback(ringing.copy(phase = CallPhase.ACTIVE)))
        assertFalse(shouldPlayOutgoingRingback(ringing.copy(direction = CallDirection.INCOMING)))
    }

    // #396 multi-send pacing

    @Test
    fun multiSendIsSpacedOut() {
        val random = Random(7)
        repeat(200) {
            val gap = multiSendGapMs(random)
            assertTrue(gap in 2_000L until 4_500L)
        }
        assertTrue(abs(multiSendGapMs(Random(1)) - multiSendGapMs(Random(2))) >= 0L)
    }
}
