package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Messages kept after the sender deleted them: a small red mark before the time, no extra row.
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class DeletedMarkScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun msg(id: String, body: String, fromMe: Boolean, deleted: Boolean, type: String = "TEXT") = MessageEntity(
        id = id,
        chatJid = "1@g.us",
        senderJid = "2@s.whatsapp.net",
        isFromMe = fromMe,
        timestamp = 1_764_870_000_000L,
        body = body,
        msgType = type,
        durationSec = if (type == "PTT") 4 else 0,
        waveformCsv = if (type == "PTT") List(64) { 20 + (it * 37) % 80 }.joinToString(",") else "",
        isDeletedBySender = deleted,
        deletedAt = if (deleted) 1_764_870_120_000L else 0L
    )

    @Test
    fun deletedMarkSitsByTheTime() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h560dp-xxhdpi")
        val rows = listOf(
            msg("a", "See you at 8", fromMe = false, deleted = false),
            msg("b", "See you at 8", fromMe = false, deleted = true),
            msg("c", "This one was long enough to wrap onto a second line before it got deleted", fromMe = false, deleted = true),
            msg("d", "ok", fromMe = true, deleted = true),
            msg("e", "", fromMe = false, deleted = true, type = "PTT")
        )
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                val colors = LocalWaColors.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.chatCanvas)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rows.forEach { m ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (m.isFromMe) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(if (m.isFromMe) colors.outgoingBubble else colors.incomingBubble)
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                    .widthIn(max = 300.dp)
                            ) {
                                if (m.msgType == "PTT") {
                                    VoiceNoteBubble(msg = m, ghostPlayedActive = false, onManualSendPlayedReceipt = {})
                                } else {
                                    InlineTimestampMessage(msg = m)
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/deleted_mark.png")
        composeRule.onAllNodesWithContentDescriptionCount("Deleted · ", expected = 4)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCount(
        text: String,
        expected: Int
    ) {
        val n = onAllNodes(
            androidx.compose.ui.test.hasContentDescription(text, substring = true),
            useUnmergedTree = true
        ).fetchSemanticsNodes().size
        org.junit.Assert.assertEquals(expected, n)
    }
}
