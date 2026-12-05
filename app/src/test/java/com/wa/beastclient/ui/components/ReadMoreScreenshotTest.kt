package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Long messages show their start and "Read more", like WhatsApp (#473). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class ReadMoreScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val longText = (1..60).joinToString(" ") { "Sentence number $it of a long message." }

    @Test
    fun cutRules() {
        assertNull(readMoreCut("short"))
        assertNull(readMoreCut("a".repeat(READ_MORE_CHARS + 50)))
        val cut = readMoreCut(longText)!!
        assertTrue(cut.length <= READ_MORE_CHARS)
        assertTrue(longText.startsWith(cut))
        assertTrue(longText[cut.length].isWhitespace())
        // Never splits an emoji in two.
        val emoji = "😀".repeat(500)
        val emojiCut = readMoreCut(emoji)!!
        assertEquals(0, emojiCut.length % 2)
    }

    @Test
    fun longTextCollapsesAndOpensInPlace() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h900dp-xxhdpi")
        val msg = MessageEntity(
            id = "long",
            chatJid = "1@s.whatsapp.net",
            senderJid = "1@s.whatsapp.net",
            isFromMe = false,
            timestamp = 1_764_870_000_000L,
            body = longText,
            msgType = "TEXT"
        )
        composeRule.setContent {
            val expanded = remember { mutableStateMapOf<String, Boolean>() }
            val readMore = remember {
                ReadMoreState(
                    isExpanded = { expanded[it] == true },
                    expand = { expanded[it] = true },
                    canCollapse = { true }
                )
            }
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                val colors = LocalWaColors.current
                CompositionLocalProvider(LocalReadMore provides readMore) {
                    Box(Modifier.fillMaxWidth().background(colors.chatCanvas).padding(8.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.incomingBubble)
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .widthIn(max = 320.dp)
                        ) {
                            InlineTimestampMessage(msg = msg)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/read_more_collapsed.png")
        composeRule.onNodeWithText("Read more", substring = true).assertExists()
        composeRule.onNodeWithText("Sentence number 60", substring = true).assertDoesNotExist()

        composeRule.onNodeWithText("Read more", substring = true)
            .performCustomAccessibilityActionWithLabel("Read more")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sentence number 60", substring = true).assertExists()
        composeRule.onNodeWithText("Read more", substring = true).assertDoesNotExist()
    }
}
