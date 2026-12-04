package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Messages used to show through the chat's see-through header and message bar. The list now
 * fades out (or, in Smooth mode, is clipped) at both edges. Checks the pixels: list color in the
 * middle, background color under the bars.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScrollEdgeFadeScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val rowColor = Color(0xFFE53935)
    private val background = Color(0xFF000000)

    private fun listUnderBars(soft: Boolean) {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().background(background)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("list")
                        .scrollEdgeFade(topEdge = { 100.dp }, bottomEdge = { 80.dp }, softEdges = soft)
                ) {
                    items(40) {
                        Box(Modifier.fillMaxWidth().height(40.dp).padding(2.dp).background(rowColor))
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertClearUnderBarsAndSolidBetween(tag: String) {
        val bmp = composeRule.onNodeWithTag("list").captureToImage().asAndroidBitmap()
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val x = bmp.width / 2
        fun redAt(dp: Float): Int = android.graphics.Color.red(bmp.getPixel(x, (dp * density).toInt().coerceIn(0, bmp.height - 1)))
        val heightDp = bmp.height / density
        assertTrue("$tag: nothing under the header (${redAt(40f)})", redAt(40f) < 10)
        assertTrue("$tag: rows visible in the middle (${redAt(heightDp / 2 + 20)})", redAt(heightDp / 2 + 20) > 200)
        assertTrue("$tag: nothing under the message bar", redAt(heightDp - 30f) < 10)
    }

    @Test
    fun softFadeHidesRowsUnderBothBars() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h640dp-xxhdpi")
        listUnderBars(soft = true)
        assertClearUnderBarsAndSolidBetween("soft")
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/scroll_edge_fade_soft.png")
    }

    @Test
    fun smoothModeClipHidesRowsUnderBothBars() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h640dp-xxhdpi")
        listUnderBars(soft = false)
        assertClearUnderBarsAndSolidBetween("clip")
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/scroll_edge_fade_clip.png")
    }

    @Test
    fun chipRowFadesOnlyOnTheSideThatScrolls() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h120dp-xxhdpi")
        composeRule.setContent {
            Column(Modifier.fillMaxSize().background(background)) {
                val scroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .width(260.dp)
                        .testTag("chips")
                        .horizontalScrollEdgeFade(scroll)
                        .horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("All", "Missed", "Incoming", "Outgoing", "Favorites", "Video").forEach {
                        Box(
                            Modifier.clip(CircleShape).background(rowColor).padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text(it, color = Color.White) }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val bmp = composeRule.onNodeWithTag("chips").captureToImage().asAndroidBitmap()
        val y = bmp.height / 2
        // At the start: the first chip is untouched, the far edge fades out.
        val nearStart = android.graphics.Color.red(bmp.getPixel(4, y))
        val farEnd = android.graphics.Color.red(bmp.getPixel(bmp.width - 2, y))
        assertTrue("start edge isn't faded at rest ($nearStart)", nearStart > 200)
        assertTrue("end edge fades out ($farEnd)", farEnd < 60)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/chip_row_edge_fade.png")
    }
}
