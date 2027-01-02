package com.wa.beastclient.ui.calling

import android.Manifest
import android.app.Application
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.CallPhase
import com.wa.beastclient.core.calling.CallStateManager
import com.wa.beastclient.core.i18n.AppStrings
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** The call buttons on the contact page really call, after the same checks as the chat. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w360dp-h780dp")
class PeerCallLauncherTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val sara = PeerCallRequest("15550001111@s.whatsapp.net", "Sara", null, isVideo = false)
    private lateinit var call: (PeerCallRequest) -> Unit
    private var ghostPromptStopped = false

    @Before
    fun setUp() {
        AppStrings.init(app)
        StealthMatrixManager.updateConfig { GlobalStealthConfig(ghostPresence = false) }
        shadowOf(app).grantPermissions(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.BLUETOOTH_CONNECT
        )
    }

    @After
    fun tearDown() {
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        CallStateManager.declineOrEndCall()
        CallStateManager.dismissFailedScreen()
    }

    private fun show(knownPeer: Boolean = true) {
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.LIGHT, assetManager = LocalContext.current.assets) {
                call = rememberPeerCallLauncher(
                    ownJid = "",
                    isKnownPeer = { knownPeer },
                    onStopGhostPrompt = { ghostPromptStopped = true }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun press(request: PeerCallRequest = sara) {
        composeRule.runOnIdle { call(request) }
        composeRule.waitForIdle()
    }

    private fun waitForCall() = composeRule.waitUntil(5_000) { CallStateManager.uiState.value.peerJid == sara.peerJid }

    @Test
    fun aKnownContactIsCalledRightAway() {
        show()
        press(sara.copy(isVideo = true))
        waitForCall()
        assertTrue(CallStateManager.uiState.value.startedAsVideo)
        assertEquals("15550001111", CallStateManager.uiState.value.peerPhoneDigits)
    }

    @Test
    fun anUnknownNumberIsAskedAboutFirst() {
        show(knownPeer = false)
        press()
        composeRule.onNodeWithText(appString(R.string.ui_chat_cold_call_safety_warning)).assertIsDisplayed()
        assertEquals(CallPhase.IDLE, CallStateManager.uiState.value.phase)
        composeRule.onNodeWithText(appString(R.string.ui_chat_place_call_anyway)).performClick()
        waitForCall()
    }

    @Test
    fun ghostModeIsAskedAboutFirst() {
        StealthMatrixManager.updateConfig { it.copy(ghostPresence = true, ghostOutboundGuardPrompt = true) }
        show()
        press()
        assertEquals(CallPhase.IDLE, CallStateManager.uiState.value.phase)
        composeRule.onNodeWithText(appString(R.string.ui_chat_send_anyway)).performClick()
        waitForCall()
        assertFalse(ghostPromptStopped)
    }

    @Test
    fun offlineModeAndMetaAiNeverCall() {
        show()
        press(sara.copy(peerJid = "13135550002@s.whatsapp.net"))
        assertEquals(appString(R.string.chat_this_chat_doesn_t_support_whatsapp), ShadowToast.getTextOfLatestToast())
        StealthMatrixManager.updateConfig { it.copy(offlineMode = true) }
        press()
        assertEquals(appString(R.string.chat_disable_offline_mode_to_place_calls), ShadowToast.getTextOfLatestToast())
        assertEquals(CallPhase.IDLE, CallStateManager.uiState.value.phase)
    }

    @Test
    fun callingTurnedOffOpensTheSetup() {
        StealthMatrixManager.updateConfig { it.copy(callBackendMode = CallBackendMode.OFF) }
        show()
        press()
        composeRule.onNodeWithText(appString(R.string.ui_calling_setup_voice_video_calling)).assertExists()
        assertEquals(CallPhase.IDLE, CallStateManager.uiState.value.phase)
    }
}
