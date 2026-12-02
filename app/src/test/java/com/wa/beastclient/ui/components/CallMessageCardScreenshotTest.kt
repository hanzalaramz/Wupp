package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Call entries in a chat and the "call back?" sheet, in dark and light themes.
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class CallMessageCardScreenshotTest(private val dark: Boolean) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>(true), arrayOf<Any>(false))
    }

    private fun call(body: String, fromMe: Boolean) = MessageEntity(
        id = body,
        chatJid = "1@s.whatsapp.net",
        senderJid = "1@s.whatsapp.net",
        isFromMe = fromMe,
        timestamp = 0L,
        body = body,
        msgType = "CALL"
    )

    @Test
    fun callCardsInBubbles() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h760dp-xxhdpi")
        val rows = listOf(
            call("Voice call|1 min 3 sec", false) to "6:41 PM",
            call("Voice call|32 sec", false) to "6:43 PM",
            call("Video call|5 min 20 sec", false) to "6:44 PM",
            call("Voice call|12 min 31 sec", true) to "6:50 PM",
            call("Missed voice call|Tap to call back", false) to "11:25 PM",
            call("Voice call|No answer", true) to "11:28 PM"
        )
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.chatCanvas)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rows.forEach { (msg, time) ->
                        val info = parseCallLog(msg)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(),
                            contentAlignment = if (msg.isFromMe) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            // Same bubble color, radius and padding as a chat message bubble.
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(if (msg.isFromMe) colors.outgoingBubble else colors.incomingBubble)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .widthIn(min = 210.dp, max = 260.dp)
                            ) {
                                CallMessageCard(info = info, timeText = time, onClick = {}, onLongClick = {})
                            }
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/call_cards_${if (dark) "dark" else "light"}.png")
    }

    @Test
    fun callBackSheetContent() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h300dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                // Same background as the sheet.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF121518) else colors.elevatedBar)
                        .padding(top = 28.dp)
                ) {
                    CallBackSheetContent(
                        name = "Talha",
                        preferVideo = false,
                        avatar = {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(androidx.compose.ui.graphics.Color(0xFFB45FCF)),
                                contentAlignment = Alignment.Center
                            ) { Text("T", color = androidx.compose.ui.graphics.Color.White) }
                        },
                        onCall = {}
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/call_back_sheet_${if (dark) "dark" else "light"}.png")
    }
}
