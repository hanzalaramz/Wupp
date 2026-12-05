package com.wa.beastclient.ui.calling

import android.app.Application
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.core.calling.CallDirection
import com.wa.beastclient.core.calling.CallPhase
import com.wa.beastclient.core.calling.CallUiState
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
 * The incoming call screen shown over the lock screen, for a voice call, a video call and a
 * call that has to be answered in the official app. In English and Arabic (right to left).
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LockScreenIncomingCallScreenshotTest(private val locale: String) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "locale={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>("en"), arrayOf<Any>("ar"))
    }

    private fun render(name: String, state: CallUiState) {
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h891dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                LockScreenIncomingCall(
                    state = state,
                    onAnswer = {},
                    onDecline = {},
                    onOpenOfficialWa = {},
                    onMessage = {}
                )
            }
        }
        composeRule.onNodeWithTag("call_slide_bar").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/lock_call_${name}_$locale.png")
    }

    private val base = CallUiState(
        phase = CallPhase.INCOMING_RINGING,
        callId = "c1",
        peerJid = "15550100@s.whatsapp.net",
        peerPhoneDigits = "15550100",
        peerName = "Alex Rivera",
        direction = CallDirection.INCOMING,
        canAnswerInApp = true,
        statusText = "Incoming voice call"
    )

    @Test
    fun voiceCall() = render("voice", base)

    @Test
    fun videoCall() = render("video", base.copy(isVideo = true, startedAsVideo = true))

    @Test
    fun officialAppOnly() = render("official", base.copy(canAnswerInApp = false))
}
