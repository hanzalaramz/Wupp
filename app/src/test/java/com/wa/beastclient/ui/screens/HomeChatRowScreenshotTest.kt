package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.ChatEntity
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
 * Home rows drawn like WhatsApp: icons before media and calls, a blue mic once a voice note
 * is played, "~ " before unsaved group members, "(You)" on your own chat, round badge.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class HomeChatRowScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val now = System.currentTimeMillis()

    private val rows = listOf(
        ChatEntity(jid = "1@s.whatsapp.net", name = "Ali", lastMessageType = "PTT",
            lastMessagePreview = "🎤 Voice message (0:06)", lastMessageTimestamp = now, unreadCount = 2),
        ChatEntity(jid = "2@s.whatsapp.net", name = "Sara", lastMessageType = "PTT",
            lastMessagePreview = "🎤 Voice message (0:12)", lastMessageStatus = "PLAYED",
            lastMessageTimestamp = now - 86_400_000L),
        ChatEntity(jid = "3@s.whatsapp.net", name = "Mom", lastMessageType = "CALL",
            lastMessagePreview = "📞 Missed voice call", lastMessageTimestamp = now - 3 * 86_400_000L),
        ChatEntity(jid = "4@s.whatsapp.net", name = "Bilal", lastMessageType = "CALL",
            lastMessagePreview = "📞 Voice call · 9 sec", lastMessageFromMe = true, lastMessageStatus = "SENT",
            lastMessageTimestamp = now - 10 * 86_400_000L),
        ChatEntity(jid = "5@g.us", name = "Family", isGroup = true, lastMessageType = "IMAGE",
            lastMessagePreview = "Trip pics", lastMessageSenderName = "Zara", lastMessageTimestamp = now, unreadCount = 14),
        ChatEntity(jid = "6@s.whatsapp.net", name = "923001234567", lastMessageType = "TEXT",
            lastMessagePreview = "Note to self", lastMessageFromMe = true, lastMessageStatus = "SENT",
            lastMessageTimestamp = now),
        ChatEntity(jid = "7@bot", name = "Meta AI", lastMessageType = "TEXT",
            lastMessagePreview = "Here's a quick recipe", lastMessageTimestamp = now),
        ChatEntity(jid = "8@s.whatsapp.net", name = "Usman", lastMessageType = "DOCUMENT",
            lastMessagePreview = "invoice.pdf", lastMessageFromMe = true, lastMessageStatus = "READ",
            lastMessageTimestamp = now)
    )

    @Test
    fun rowsLookLikeWhatsApp() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h760dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                CompositionLocalProvider(
                    LocalHomeNames provides HomeNames.of(
                        unsavedGroupSenders = setOf("5@g.us"),
                        self = SelfChatIdentity(ownJid = "6@s.whatsapp.net", pushName = "Hanzala")
                    )
                ) {
                    Column(Modifier.fillMaxSize().background(LocalWaColors.current.appSurface)) {
                        rows.forEach { chat ->
                            ChatListRow(chat = chat, onAvatarClick = {}, onRowClick = {})
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/home_rows_whatsapp.png")
    }
}
