package com.wa.beastclient.data.media

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Listening to your own recording before it's sent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VoicePreviewPlaybackTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sara = "15550100001@s.whatsapp.net"
    private val player = VoiceNotePlaybackManager
    private val file = File(app.cacheDir, "voice.ogg").apply { writeText("x") }

    private fun play(id: String) {
        player.togglePlayPause(app, messageId = id, chatJid = sara, senderLabel = "", filePath = file.path, durationHintSec = 10)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(id, player.state.value.activeMessageId)
    }

    @After
    fun backToNormal() {
        while (player.state.value.speedIndex != 0) player.cycleSpeed()
        player.stop(app)
    }

    /** Voice messages used to go back to 1x after you listened to a recording of your own. */
    @Test
    fun aPreviewPlaysAtNormalSpeedAndLeavesYourSpeedAlone() {
        play("message1")
        player.cycleSpeed()
        assertEquals(1, player.state.value.speedIndex)

        play(player.previewId(sara))
        assertEquals(0, player.state.value.speedIndex)
        play("message2")
        assertEquals(1, player.state.value.speedIndex)

        play(player.previewId(sara))
        player.stopPreview(app, sara)
        assertNull(player.state.value.activeMessageId)
        assertEquals(1, player.state.value.speedIndex)
    }
}
