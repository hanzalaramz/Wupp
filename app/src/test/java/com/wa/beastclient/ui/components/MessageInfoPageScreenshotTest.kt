package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.GroupReceiptEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/**
 * Message info as a full page: the message on the wallpaper, then Read and Delivered.
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MessageInfoPageScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val yesterday = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
        set(Calendar.HOUR_OF_DAY, 19)
        set(Calendar.MINUTE, 13)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun page(msg: MessageEntity, isGroup: Boolean, receipts: List<GroupReceiptEntity>, name: String, dark: Boolean = true, showSentFrom: Boolean = true, locale: String = "en") {
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h860dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Box(Modifier.background(colors.appSurface)) {
                    MessageInfoContent(
                        msg = msg,
                        isGroup = isGroup,
                        groupReceipts = receipts,
                        showSeconds = false,
                        use24Hour = false,
                        onBack = {},
                        showSentFrom = showSentFrom,
                        wallpaper = { mod -> DoodleBackground(modifier = mod) {} },
                        bubble = {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(15.dp))
                                        .background(colors.outgoingBubble)
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) { InlineTimestampMessage(msg = msg) }
                            }
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun mine(body: String, status: String) = MessageEntity(
        id = "3EB0A1B2C3D4E5F6",
        chatJid = "1@s.whatsapp.net",
        senderJid = "me",
        isFromMe = true,
        timestamp = yesterday,
        body = body,
        deliveryStatus = status,
        deliveredAt = yesterday + 2_000,
        readAt = if (status == "READ") yesterday + 5 * 60_000 else 0L
    )

    @Test
    fun directMessageRead() {
        page(mine("Acha", "READ"), isGroup = false, receipts = emptyList(), name = "message_info_dm")
        composeRule.onNodeWithText("Read").assertExists()
        composeRule.onNodeWithText("Delivered").assertExists()
        composeRule.onNodeWithText("Yesterday, 7:18 PM").assertExists()
        composeRule.onNodeWithText("Yesterday, 7:13 PM").assertExists()
    }

    @Test
    fun directMessageDeliveredOnly() {
        page(mine("On my way", "DELIVERED"), isGroup = false, receipts = emptyList(), name = "message_info_dm_delivered_light", dark = false)
        composeRule.onNodeWithText("—").assertExists()
    }

    @Test
    fun groupMessage() {
        val msg = mine("Who's coming tonight?", "READ").copy(chatJid = "1@g.us")
        val receipts = listOf(
            GroupReceiptEntity(messageId = msg.id, participantJid = "111@s.whatsapp.net", participantName = "Abdullah", status = "READ", timestamp = yesterday + 60_000),
            GroupReceiptEntity(messageId = msg.id, participantJid = "222@s.whatsapp.net", participantName = "Suhaib", status = "READ", timestamp = yesterday + 90_000),
            GroupReceiptEntity(messageId = msg.id, participantJid = "333@s.whatsapp.net", participantName = "Maaz", status = "DELIVERED", timestamp = yesterday + 4_000)
        )
        page(msg, isGroup = true, receipts = receipts, name = "message_info_group")
        composeRule.onNodeWithText("Read by").assertExists()
        composeRule.onNodeWithText("Delivered to").assertExists()
        composeRule.onNodeWithText("Maaz").assertExists()
    }

    private fun theirs(id: String) = MessageEntity(
        id = id,
        chatJid = "1@s.whatsapp.net",
        senderJid = "1@s.whatsapp.net",
        isFromMe = false,
        timestamp = yesterday,
        body = "Running late, start without me"
    )

    @Test
    fun saysWhereAMessageWasSentFrom() {
        page(theirs("3A" + "7".repeat(18)), isGroup = false, receipts = emptyList(), name = "message_info_sent_from")
        composeRule.onNodeWithText("Sent from").assertExists()
        composeRule.onNodeWithText("iPhone (likely)").assertExists()
    }

    @Test
    fun sentFromInArabic() {
        page(theirs("3EB0" + "7".repeat(18)), isGroup = false, receipts = emptyList(), name = "message_info_sent_from_ar", dark = false, locale = "ar-ldrtl")
        composeRule.onNodeWithText("أُرسلت من").assertExists()
        composeRule.onNodeWithText("الويب أو الكمبيوتر (على الأرجح)").assertExists()
    }

    @Test
    fun ownMessageMayBeFromWupp() {
        val msg = mine("Acha", "READ").copy(id = "3EB0" + "7".repeat(18))
        page(msg, isGroup = false, receipts = emptyList(), name = "message_info_sent_from_own")
        composeRule.onNodeWithText("Wupp, web or desktop (likely)").assertExists()
    }

    @Test
    fun noSentFromWhenItIsUnknown() {
        page(theirs("B1" + "7".repeat(30)), isGroup = false, receipts = emptyList(), name = "message_info_sent_from_unknown")
        composeRule.onNodeWithText("Received").assertExists()
        composeRule.onNodeWithText("Sent from").assertDoesNotExist()
    }

    @Test
    fun noSentFromWhenTurnedOff() {
        page(theirs("3A" + "7".repeat(18)), isGroup = false, receipts = emptyList(), name = "message_info_sent_from_off", showSentFrom = false)
        composeRule.onNodeWithText("Received").assertExists()
        composeRule.onNodeWithText("Sent from").assertDoesNotExist()
    }

    @Test
    fun dayWords() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 4, 15, 0) }.timeInMillis
        fun at(day: Int, month: Int = Calendar.DECEMBER, year: Int = 2026) =
            Calendar.getInstance().apply { set(year, month, day, 19, 13) }.timeInMillis
        val morning = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 4, 7, 13) }.timeInMillis
        assertEquals("Today, 7:13 AM", formatInfoDateTime(morning, now, false, false))
        assertEquals("Yesterday, 7:13 PM", formatInfoDateTime(at(3), now, false, false))
        assertEquals("Monday, 7:13 PM", formatInfoDateTime(at(30, Calendar.NOVEMBER), now, false, false))
        assertEquals("November 20, 7:13 PM", formatInfoDateTime(at(20, Calendar.NOVEMBER), now, false, false))
        assertEquals("Dec 4, 2025, 7:13 PM", formatInfoDateTime(at(4, year = 2025), now, false, false))
    }
}
