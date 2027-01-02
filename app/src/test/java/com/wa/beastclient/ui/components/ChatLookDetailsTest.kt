package com.wa.beastclient.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.domain.stealth.bubbleRadiusFromStored
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.WuppIconPack
import com.wa.beastclient.ui.screens.isBrightUnderTime
import com.wa.beastclient.ui.theme.DEFAULT_BUBBLE_RADIUS_DP
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The small rules behind the chat's look: corner size, corner shape, photo fade and icons. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatLookDetailsTest {

    @After
    fun tearDown() = StealthMatrixManager.updateConfig { GlobalStealthConfig() }

    /** 15 was saved for everyone who ever changed any setting, so on its own it isn't a choice. */
    @Test
    fun oldDefaultCornersMoveToTheNewOnes() {
        assertEquals(DEFAULT_BUBBLE_RADIUS_DP, bubbleRadiusFromStored(stored = 15, oldDefaultPicked = false))
        assertEquals(15, bubbleRadiusFromStored(stored = 15, oldDefaultPicked = true))
        assertEquals("a size someone picked stays", 8, bubbleRadiusFromStored(stored = 8, oldDefaultPicked = false))
        assertEquals(24, bubbleRadiusFromStored(stored = 99, oldDefaultPicked = false))
    }

    /** The same through the real settings file, from an older version's save to a new choice of 15. */
    @Test
    fun savedCornersSurviveARestart() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { GlobalStealthConfig(bubbleCornerRadiusDp = 15) }
        val saved = StealthMatrixManager.exportPortableSettings()
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        StealthMatrixManager.importPortableSettings(saved)
        assertEquals("15 picked now stays", 15, StealthMatrixManager.config.value.bubbleCornerRadiusDp)

        // An older version wrote 15 without saying whether anyone picked it.
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        StealthMatrixManager.importPortableSettings(saved.filterKeys { !it.contains("15_picked") })
        assertEquals(DEFAULT_BUBBLE_RADIUS_DP, StealthMatrixManager.config.value.bubbleCornerRadiusDp)
    }

    /** A bubble with a tail has the same corners as the ones above it, apart from the tail's own. */
    @Test
    fun tailBubbleIsAsRoundAsThePlainOne() {
        val tail = 5.5f * SCALE
        val plain = draw(RoundedCornerShape(19.dp), width = 200f * SCALE)
        listOf(false, true).forEach { onTop ->
            val sent = draw(TailBubbleShape(isFromMe = true, showTail = true, cornerRadiusDp = 19, tailOnTop = onTop), 200f * SCALE + tail)
            val corner = (19 * SCALE).toInt()
            var different = 0
            // Both corners away from the tail.
            for (y in 0 until plain.height) for (x in 0 until corner) {
                if (abs(Color.alpha(plain.getPixel(x, y)) - Color.alpha(sent.getPixel(x, y))) > 40) different++
            }
            assertTrue("tail on top: $onTop, $different pixels differ", different <= 4)
        }
    }

    private fun draw(shape: Shape, width: Float): Bitmap {
        val size = Size(width, 80f * SCALE)
        val image = ImageBitmap(size.width.toInt(), size.height.toInt())
        CanvasDrawScope().draw(Density(SCALE), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), size) {
            drawOutline(shape.createOutline(size, layoutDirection, this), androidx.compose.ui.graphics.Color.Black)
        }
        return image.asAndroidBitmap()
    }

    /** Only a bright bottom corner gets the fade that keeps the white time readable. */
    @Test
    fun onlyBrightPhotosAreFaded() {
        fun photo(top: Int, bottom: Int) = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.drawColor(top)
            canvas.drawRect(0f, 330f, 300f, 400f, Paint().apply { color = bottom })
        }
        assertTrue(isBrightUnderTime(photo(Color.BLACK, Color.WHITE)))
        assertFalse(isBrightUnderTime(photo(Color.WHITE, Color.BLACK)))
        assertFalse(isBrightUnderTime(photo(Color.WHITE, 0xFF5A5A5A.toInt())))
    }

    /** An icon pack someone picked still replaces the chat's own line icons. */
    @Test
    fun iconPacksStillApply() {
        assertSame(ChatIcons.Videocam, WuppIconPack.CLASSIC.resolve(ChatIcons.Videocam))
        assertSame(ChatIcons.Videocam, WuppIconPack.OUTLINE.resolve(ChatIcons.Videocam))
        listOf(WuppIconPack.THREAD, WuppIconPack.SHARP, WuppIconPack.DUOTONE, WuppIconPack.PIXEL).forEach { pack ->
            assertNotSame(pack.name, ChatIcons.Videocam, pack.resolve(ChatIcons.Videocam))
            assertSame(pack.name, pack.resolve(Icons.Rounded.Videocam).name, pack.resolve(ChatIcons.Videocam).name)
        }
    }

    private companion object {
        const val SCALE = 3f
    }
}
