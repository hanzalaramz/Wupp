package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.kyant.backdrop.isRenderEffectSupported
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Smooth mode turns the glass top bar from live blur into the frosted look, and stops
 * recording the content behind it. Both looks must still draw the bar and its title.
 *
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SmoothModeGlassScreenshotTest(
    private val smooth: Boolean,
    private val dark: Boolean
) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "smooth={0}_dark={1}")
        fun params(): List<Array<Any>> = listOf(
            arrayOf<Any>(false, false),
            arrayOf<Any>(false, true),
            arrayOf<Any>(true, false),
            arrayOf<Any>(true, true)
        )
    }

    @Test
    fun glassBarFollowsSmoothMode() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h200dp-xxhdpi")
        var live: Boolean? = null

        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                smoothMode = smooth,
                assetManager = LocalContext.current.assets
            ) {
                val backdrop = rememberWuppBackdropState()
                live = backdrop.live
                Box {
                    // Busy, colourful content for the glass to sit over.
                    Column(Modifier.fillMaxWidth().wuppBackdropSource(backdrop)) {
                        listOf(Color(0xFF2E7D32), Color(0xFFF9A825), Color(0xFF1565C0), Color(0xFFC62828))
                            .forEach { Box(Modifier.fillMaxWidth().height(50.dp).background(it)) }
                    }
                    WuppGlassTopBar(
                        backdropState = backdrop,
                        classicMode = false,
                        // Real bars set the theme text colour; a bare Text would be black in dark mode.
                        center = { Text("Chats", color = LocalWaColors.current.textPrimary) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Smooth mode always turns the live glass off; otherwise it's live wherever
        // RenderEffect exists.
        assertEquals(!smooth && isRenderEffectSupported(), live)
        val mode = if (smooth) "smooth" else "live"
        val theme = if (dark) "dark" else "light"
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/glass_bar_${mode}_$theme.png")
    }
}
