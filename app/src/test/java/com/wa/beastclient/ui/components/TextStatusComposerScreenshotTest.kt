package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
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

/**
 * Text status, like WhatsApp: a full-screen colour canvas with close, font and colour buttons on
 * top, "My status" bottom-left and the send button once there's text.
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class TextStatusComposerScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(text: String, colorIndex: Int, fontIndex: Int = 0, onDismiss: () -> Unit = {}) {
        RuntimeEnvironment.setQualifiers("en-w411dp-h860dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                TextStatusCanvas(
                    onDismiss = onDismiss,
                    initialText = text,
                    initialColorIndex = colorIndex,
                    initialFontIndex = fontIndex,
                    autoFocus = false
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun emptyCanvasHasNoSendButton() {
        show(text = "", colorIndex = 0)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/status_text_empty.png")
        assertEquals(0, composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Send")).fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("Change font").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Change color").assertIsDisplayed()
    }

    @Test
    fun typedStatusShowsSendButton() {
        show(text = "Off to the beach this weekend", colorIndex = 6, fontIndex = 3)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/status_text_typed.png")
        composeRule.onNodeWithContentDescription("Send").assertIsDisplayed()
    }

    @Test
    fun closeButtonDismisses() {
        var dismissed = false
        show(text = "", colorIndex = 1, onDismiss = { dismissed = true })
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertEquals(true, dismissed)
    }
}
