package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.R
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.max

/**
 * The floating tab bar in every app language: each label must stay inside the rounded
 * active pill. Long words ("Güncellemeler", "Aggiornamenti", "Communautés") used to run
 * past the pill's round ends on 5+ tab layouts.
 *
 * Screenshots go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class NavBarLabelFitScreenshotTest(
    private val locale: String,
    private val sevenTabs: Boolean,
    private val dark: Boolean,
    private val largeFont: Boolean,
    private val classic: Boolean
) {
    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_seven={1}_dark={2}_largeFont={3}_classic={4}")
        fun params(): List<Array<Any>> = listOf("en", "ar", "de", "es", "fr", "it", "tr").flatMap { lang ->
            listOf(
                arrayOf<Any>(lang, false, false, false, false),
                arrayOf<Any>(lang, true, true, false, false),
                arrayOf<Any>(lang, false, true, true, false),
                arrayOf<Any>(lang, true, false, false, true)
            )
        }
    }

    @Test
    fun labelsStayInsideTheRoundPill() {
        RuntimeEnvironment.setQualifiers("$locale-w360dp-h160dp-xxhdpi")
        if (largeFont) RuntimeEnvironment.setFontScale(1.3f)

        val labels = mutableListOf<String>()
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                val tabLabels = listOf(
                    stringResource(R.string.nav_chats),
                    stringResource(R.string.nav_groups),
                    stringResource(R.string.nav_updates),
                    stringResource(R.string.nav_channels),
                    stringResource(R.string.nav_communities),
                    stringResource(R.string.nav_calls),
                    stringResource(R.string.nav_you)
                )
                labels.clear()
                labels += if (sevenTabs) tabLabels else tabLabels.filterIndexed { i, _ -> i != 1 && i != 3 }
                Box(Modifier.fillMaxWidth().background(LocalWaColors.current.appSurface)) {
                    WuppGlassNavBar(
                        currentTab = 1,
                        classicMode = classic,
                        unreadChatsCount = 12,
                        onSelectTab = {},
                        separateGroupsAndChats = sevenTabs,
                        separateChannelsTab = sevenTabs,
                        unreadGroupsCount = 3,
                        chatsLabel = tabLabels[0],
                        groupsLabel = tabLabels[1],
                        updatesLabel = tabLabels[2],
                        channelsLabel = tabLabels[3],
                        communitiesLabel = tabLabels[4],
                        callsLabel = tabLabels[5],
                        youLabel = tabLabels[6],
                        trailingActionIcon = Icons.Rounded.Add,
                        trailingActionDescription = "new",
                        onTrailingActionClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val name = "nav_${locale}_${if (sevenTabs) 7 else 5}tabs_${if (dark) "dark" else "light"}${if (largeFont) "_font130" else ""}${if (classic) "_classic" else ""}"
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

        val fontScale = if (largeFont) 1.3f else 1f
        assertTrue("expected tab labels", labels.isNotEmpty())
        for (label in labels) {
            val tab = composeRule.onNodeWithContentDescription(label).getBoundsInRoot()
            val text = composeRule.onNodeWithText(label, useUnmergedTree = true).getBoundsInRoot()
            val tabW = tab.right - tab.left
            val tabH = tab.bottom - tab.top
            val textW = text.right - text.left
            assertTrue("[$name] '$label' has zero width", textW > 0.dp)
            // Check the label's lower glyph edge (not the empty bottom of its line box), the
            // same point the layout code uses.
            val lineHeight = (12f * fontScale).dp
            val glyphY = text.bottom - lineHeight * 0.3f
            val centerX = (tab.left + tab.right) / 2
            val centerY = (tab.top + tab.bottom) / 2
            if (classic) {
                // Flat bar: no pill, the label only has to stay inside its own tab.
                assertTrue(
                    "[$name] '$label' spills out of its tab: tab=$tab text=$text",
                    text.left >= tab.left - 0.75.dp && text.right <= tab.right + 0.75.dp
                )
                continue
            }
            for (x in listOf(text.left, text.right)) {
                assertTrue(
                    "[$name] '$label' pokes out of the pill: tab=${tabW}x$tabH text=$text",
                    insideCapsule(x - centerX, glyphY - centerY, tabW, tabH, slack = 0.75.dp)
                )
            }
        }
    }

    private fun insideCapsule(dx: Dp, dy: Dp, w: Dp, h: Dp, slack: Dp): Boolean {
        val r = minOf(w.value, h.value) / 2f
        val x = max(abs(dx.value) - max(w.value / 2f - r, 0f), 0f)
        val y = max(abs(dy.value) - max(h.value / 2f - r, 0f), 0f)
        val rr = r + slack.value
        return x * x + y * y <= rr * rr
    }
}
