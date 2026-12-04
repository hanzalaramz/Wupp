package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The time on a one-line message sits a little below the text, like WhatsApp, and makes the
 * bubble a bit taller instead of sharing the text's line.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MessageTimeLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun msg(id: String, body: String, fromMe: Boolean, status: String = "READ") = MessageEntity(
        id = id,
        chatJid = "1@s.whatsapp.net",
        senderJid = if (fromMe) "me@s.whatsapp.net" else "1@s.whatsapp.net",
        isFromMe = fromMe,
        timestamp = 1_764_870_840_000L,
        body = body,
        deliveryStatus = status
    )

    @Test
    fun timeSitsBelowTheTextLine() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h500dp-xxhdpi")
        var oneLine = Rect.Zero
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Column(
                    Modifier.fillMaxSize().background(colors.appSurface).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        msg("1", "Agr hai", true),
                        msg("2", "Nae Hy pagl", false),
                        msg("3", "Mma k Liye Lele kuch", true, "DELIVERED"),
                        msg("4", "Paisy bhi ni hyn mery pas", false),
                        msg("5", "A longer message that wraps onto a second line so the time drops under it", true, "SENT")
                    ).forEach { m ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (m.isFromMe) Alignment.CenterEnd else Alignment.CenterStart) {
                            Box(
                                Modifier
                                    .widthIn(max = 320.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (m.isFromMe) colors.outgoingBubble else colors.incomingBubble)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .then(if (m.id == "1") Modifier.testTag("one").onGloballyPositioned { oneLine = it.boundsInRoot() } else Modifier)
                            ) {
                                InlineTimestampMessage(msg = m)
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("one").assertExists()
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val heightDp = oneLine.height / density
        assertTrue("time drops below the 20.5dp text line ($heightDp dp)", heightDp > 23f)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/message_time_layout.png")
    }
}
