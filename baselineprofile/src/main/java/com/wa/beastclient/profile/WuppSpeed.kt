package com.wa.beastclient.profile

import androidx.benchmark.macro.ArtMetric
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the profile changes right after installing, before Android has learned anything itself.
 * Every pair runs on the same emulator, so compare only the two numbers of a pair.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class WuppSpeed {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private val app = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.wupp.app"
    private val phone = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val withProfile = CompilationMode.Partial(BaselineProfileMode.Require)

    @Before
    fun fillInChats() {
        phone.executeShellCommand("svc wifi disable")
        phone.executeShellCommand("svc data disable")
        phone.executeShellCommand("pm grant $app android.permission.POST_NOTIFICATIONS")
        val answer = phone.executeShellCommand("content call --uri content://$app.samples --method fill")
        check("done=fill" in answer) { "The sample chats said: $answer" }
    }

    @Test
    fun startWithoutProfile() = start(CompilationMode.None())

    @Test
    fun startWithProfile() = start(withProfile)

    @Test
    fun firstScrollWithoutProfile() = firstScroll(CompilationMode.None())

    @Test
    fun firstScrollWithProfile() = firstScroll(withProfile)

    private fun start(mode: CompilationMode) = rule.measureRepeated(
        packageName = app,
        metrics = listOf(StartupTimingMetric(), ArtMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 12,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
        see(By.text("Weekend trip"))
    }

    /** Scrolls the chat list, opens a chat and scrolls that, all for the first time since the start. */
    private fun firstScroll(mode: CompilationMode) = rule.measureRepeated(
        packageName = app,
        metrics = listOf(
            FrameTimingMetric(),
            // Only the app's own work for each frame. The emulator's slow graphics stay out of it.
            TraceSectionMetric("Choreographer#doFrame%", TraceSectionMetric.Mode.Sum),
            ArtMetric()
        ),
        compilationMode = mode,
        iterations = 10,
        setupBlock = {
            killProcess()
            pressHome()
            startActivityAndWait()
            see(By.text("Weekend trip"))
        }
    ) {
        swipe(from = 0.75, to = 0.3)
        swipe(from = 0.35, to = 0.8)
        see(By.text("Weekend trip")).click()
        see(By.desc("Attach"))
        repeat(5) { swipe(from = 0.35, to = 0.8) }
    }

    private fun see(what: BySelector) =
        checkNotNull(phone.wait(Until.findObject(what), 10_000L)) { "Can't find $what" }

    private fun swipe(from: Double, to: Double) {
        val h = phone.displayHeight
        phone.swipe(phone.displayWidth / 2, (h * from).toInt(), phone.displayWidth / 2, (h * to).toInt(), 30)
        phone.waitForIdle()
    }
}
