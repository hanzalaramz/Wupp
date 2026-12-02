package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.MessageEntity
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
 * View-once messages in a standard-mode chat: "Open in official WhatsApp" and "Opened".
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ViewOnceSlimRowScreenshotTest(private val dark: Boolean) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>(true), arrayOf<Any>(false))
    }

    @Test
    fun viewOnceRows() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h300dp-xxhdpi")
        val msg = MessageEntity(
            id = "vo",
            chatJid = "1@g.us",
            senderJid = "2@s.whatsapp.net",
            timestamp = 0L,
            msgType = "VIDEO",
            isViewOnce = true
        )
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.chatCanvas)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("Open in official WhatsApp", false, "2:01 PM"),
                        Triple("Opened", true, "1:59 PM")
                    ).forEach { (text, opened, time) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(colors.incomingBubble)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            ViewOnceSlimRow(
                                text = text,
                                iconTint = if (opened) colors.textSecondary else colors.brightGreen,
                                textColor = if (opened) colors.textSecondary else colors.textPrimary,
                                italic = opened,
                                contentDescription = text,
                                timeText = time,
                                msg = msg,
                                onClick = {},
                                onLongClick = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/view_once_rows_${if (dark) "dark" else "light"}.png")
    }
}
