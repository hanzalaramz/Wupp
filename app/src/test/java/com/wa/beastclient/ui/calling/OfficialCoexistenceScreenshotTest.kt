package com.wa.beastclient.ui.calling

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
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
 * The "WhatsApp is on this phone too" card, which covers message and call alerts, in English and
 * Turkish (long text). Screenshots go to app/build/outputs/roborazzi with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class OfficialCoexistenceScreenshotTest(private val locale: String) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "locale={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>("en"), arrayOf<Any>("tr"))
    }

    @Test
    fun coexistenceCard() {
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h760dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                Box(Modifier.fillMaxSize().background(LocalWaColors.current.appSurface).padding(16.dp)) {
                    OfficialWhatsAppCallCoexistenceSection(
                        officialPkg = "com.whatsapp",
                        stealth = GlobalStealthConfig()
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/official_coexistence_$locale.png")
    }
}
