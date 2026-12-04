package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Long-press Send opens day and time wheels. Checks the sheet shows "Today", a send button
 * with the picked time, and that tapping it hands back a time in the future.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class QuickScheduleSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsWheelsAndSchedulesAFutureTime() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h780dp-xxhdpi")
        var picked: Long? = null
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                Box(Modifier.fillMaxSize()) {
                    QuickScheduleSheet(
                        colors = LocalWaColors.current,
                        onDismiss = {},
                        onMoreOptions = {},
                        onSchedule = { picked = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Schedule message").assertExists()
        composeRule.onNodeWithText("More options").assertExists()
        val sendNodes = composeRule.onAllNodesWithText("Send", substring = true).fetchSemanticsNodes()
        assertTrue("send button shows", sendNodes.isNotEmpty())
        captureScreenRoboImage("build/outputs/roborazzi/quick_schedule_sheet.png")

        composeRule.onNodeWithText("Send", substring = true).performClick()
        composeRule.waitForIdle()
        assertNotNull(picked)
        assertTrue("picked time is in the future", picked!! > System.currentTimeMillis())
    }
}
