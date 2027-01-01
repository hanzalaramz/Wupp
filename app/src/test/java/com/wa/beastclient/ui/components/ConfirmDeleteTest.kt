package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wa.beastclient.core.i18n.AppStrings
import com.wa.beastclient.domain.scheduling.ScheduledMessage
import com.wa.beastclient.domain.scheduling.ScheduledMessageManager
import com.wa.beastclient.domain.scheduling.ScheduledRepeatType
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Deleting a scheduled message asks first, and its buttons are big enough to hit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ConfirmDeleteTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val deleted = mutableListOf<String>()
    private val context get() = RuntimeEnvironment.getApplication()

    @After
    fun clear() = ScheduledMessageManager.deleteScheduledMessage(context, "m1")

    private fun showSheet(locale: String, mode: WuppThemeMode = WuppThemeMode.LIGHT, fontScale: Float = 1f) {
        RuntimeEnvironment.setQualifiers("$locale-w360dp-h780dp-xxhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        AppStrings.init(context)
        ScheduledMessageManager.scheduleMessage(
            context,
            ScheduledMessage(
                id = "m1",
                chatJid = "15550001111@s.whatsapp.net",
                chatTitle = "Sara Malik",
                text = "Happy birthday!",
                scheduledEpochMs = System.currentTimeMillis() + 86_400_000L,
                repeatType = ScheduledRepeatType.DAILY
            )
        )
        composeRule.setContent { Sheet(mode) }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Sheet(mode: WuppThemeMode) {
        WuppTheme(themeMode = mode, assetManager = LocalContext.current.assets) {
            ScheduledMessagesSheet(
                colors = LocalWaColors.current,
                onDismiss = {},
                onOpenComposer = { _, _ -> },
                onEditMessage = {},
                onPauseMessage = {},
                onResumeMessage = {},
                onDeleteMessage = { deleted += it },
                onRetryMessage = {}
            )
        }
    }

    @Test
    fun deletingAsksFirst() {
        showSheet("en")
        composeRule.onNodeWithContentDescription("Delete").performClick()
        composeRule.onNodeWithText("Delete scheduled message?").assertIsDisplayed()
        captureScreenRoboImage("build/outputs/roborazzi/scheduled_delete_confirm.png")
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), deleted)

        composeRule.onNodeWithContentDescription("Delete").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("m1"), deleted)
        composeRule.onNodeWithText("Delete scheduled message?").assertDoesNotExist()
    }

    @Test
    fun theButtonsAreFullSize() {
        showSheet("en", WuppThemeMode.AMOLED)
        for (label in listOf("Pause", "Edit", "Delete")) {
            composeRule.onNodeWithContentDescription(label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        captureScreenRoboImage("build/outputs/roborazzi/scheduled_buttons.png")
    }

    @Test
    fun arabicWithLargeText() {
        showSheet("ar", fontScale = 2f)
        captureScreenRoboImage("build/outputs/roborazzi/scheduled_buttons_ar_large.png")
    }
}
