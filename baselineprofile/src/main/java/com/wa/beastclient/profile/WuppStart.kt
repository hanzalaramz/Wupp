package com.wa.beastclient.profile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** How long a cold start takes right after installing, with and without the profile. */
@RunWith(AndroidJUnit4::class)
class WuppStart {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private val app = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.wupp.app"
    private val phone = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun fillInChats() {
        phone.executeShellCommand("svc wifi disable")
        phone.executeShellCommand("svc data disable")
        phone.executeShellCommand("pm grant $app android.permission.POST_NOTIFICATIONS")
        val answer = phone.executeShellCommand("content call --uri content://$app.samples --method fill")
        check("done=fill" in answer) { "The sample chats said: $answer" }
    }

    @Test
    fun withoutProfile() = start(CompilationMode.None())

    @Test
    fun withProfile() = start(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun start(mode: CompilationMode) = rule.measureRepeated(
        packageName = app,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 12,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
        check(phone.wait(Until.hasObject(By.text("Weekend trip")), 10_000L)) { "The chats never showed up" }
    }
}
