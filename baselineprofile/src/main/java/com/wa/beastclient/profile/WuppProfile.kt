package com.wa.beastclient.profile

import android.graphics.Point
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uses Wupp like a person would, with made-up chats, while Android notes which code runs. The
 * notes become the baseline profile (compiled when Wupp is installed) and the startup profile
 * (placed together, so a start reads less).
 *
 * The build used here has no engine and the emulator is offline, so nothing reaches WhatsApp.
 * A step that can't find its button fails the recording instead of leaving a hole in it.
 */
@RunWith(AndroidJUnit4::class)
class WuppProfile {
    @get:Rule
    val rule = BaselineProfileRule()

    private val app = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.wupp.app"
    private val phone = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun fillInChats() {
        phone.executeShellCommand("svc wifi disable")
        phone.executeShellCommand("svc data disable")
        phone.executeShellCommand("pm grant $app android.permission.POST_NOTIFICATIONS")
        phone.executeShellCommand("pm grant $app android.permission.READ_CONTACTS")
        samples("fill")
    }

    @Test
    fun start() = rule.collect(packageName = app, maxIterations = 6, stableIterations = 2, includeInStartupProfile = true) {
        openWupp()
    }

    @Test
    fun chatList() = rule.collect(packageName = app, maxIterations = 3, stableIterations = 1) {
        openWupp()
        step("chat list")
        repeat(4) { swipeUp() }
        repeat(5) { swipeDown() }
        tap(By.textStartsWith("Unread"), "the Unread filter")
        tap(By.text("All"), "the All filter")

        tap(By.text("Search chats or contacts…"), "the search box")
        type("tent")
        step("search")
        swipeUp()
        back()
        back()

        for (tab in listOf("Updates", "Communities", "Calls")) {
            tap(By.text(tab), "the $tab tab")
            step(tab)
            swipeUp()
            swipeDown()
        }
    }

    @Test
    fun settings() = rule.collect(packageName = app, maxIterations = 3, stableIterations = 1) {
        openWupp()
        tap(By.text("You"), "the You tab")
        step("settings")
        repeat(4) { swipeUp() }
        repeat(4) { swipeDown() }
    }

    @Test
    fun chat() = rule.collect(packageName = app, maxIterations = 3, stableIterations = 1) {
        openWupp()
        tap(By.text("Weekend trip"), "the group")
        see(By.desc("Attach"), "the message bar")
        step("chat")
        repeat(8) { swipeDown() }
        step("older messages")
        repeat(4) { swipeUp() }
        tap(By.desc("Scroll to latest message"), "the button down to the newest message")
        samples("message")
        see(By.textContains("See you all there"), "a message that just arrived")

        phone.longPress(see(By.textContains("See you all there"), "the newest message"))
        see(By.text("Copy"), "the message menu")
        step("message menu")
        back()

        tap(By.desc("Attach"), "the attach button")
        see(By.text("Document"), "the attach tray")
        step("attach tray")
        back()

        tap(By.desc("Emoji"), "the emoji button")
        step("emoji")
        back()

        type("On my way")
        step("typing")
        back()
        back()
        see(By.text("Mina Park"), "the chat list again")
    }

    @Test
    fun photosAndContact() = rule.collect(packageName = app, maxIterations = 3, stableIterations = 1) {
        openWupp()
        tap(By.text("Sara Lind"), "a chat with one person")
        see(By.desc("Attach"), "the message bar")
        findUpwards(By.desc("Look at this"), "a photo").click()
        phone.waitForIdle()
        step("photo")
        back()
        tap(By.text("Sara Lind"), "the name on top")
        step("contact")
        repeat(3) { swipeUp() }
        repeat(3) { swipeDown() }
        back()
        back()
    }

    private fun MacrobenchmarkScope.openWupp() {
        killProcess()
        pressHome()
        startActivityAndWait()
        see(By.text("Weekend trip"), "the chats")
    }

    /** See SampleChatsProvider. */
    private fun samples(method: String) {
        val answer = phone.executeShellCommand("content call --uri content://$app.samples --method $method")
        check("done=$method" in answer) { "The sample chats said: $answer" }
    }

    private fun see(what: BySelector, name: String): UiObject2 =
        phone.wait(Until.findObject(what), WAIT_MS) ?: missing(name)

    private fun tap(what: BySelector, name: String) {
        see(what, name).click()
        phone.waitForIdle()
    }

    private fun findUpwards(what: BySelector, name: String): UiObject2 {
        repeat(12) {
            phone.findObject(what)?.let { return it }
            swipeDown()
        }
        missing(name)
    }

    private fun type(text: String) {
        val box = see(By.clazz("android.widget.EditText"), "a text box")
        box.click()
        text.indices.forEach { box.text = text.take(it + 1) }
        phone.waitForIdle()
    }

    private fun UiDevice.longPress(on: UiObject2) {
        val at: Point = on.visibleCenter
        swipe(at.x, at.y, at.x, at.y, 120)
        waitForIdle()
    }

    private fun swipeUp() = swipe(from = 0.75, to = 0.3)
    private fun swipeDown() = swipe(from = 0.35, to = 0.8)

    private fun swipe(from: Double, to: Double) {
        val h = phone.displayHeight
        phone.swipe(phone.displayWidth / 2, (h * from).toInt(), phone.displayWidth / 2, (h * to).toInt(), 12)
        phone.waitForIdle()
    }

    private fun back() {
        phone.pressBack()
        phone.waitForIdle()
    }

    private fun missing(name: String): Nothing {
        step("missing $name")
        phone.dumpWindowHierarchy(File(pictures, "missing.xml"))
        error("Can't find $name")
    }

    /** A picture of every step, kept with the recording, to check that it did what it says. */
    private fun step(name: String) {
        phone.takeScreenshot(File(pictures, "${name.replace(' ', '_')}.png"), 0.5f, 80)
    }

    private val pictures: File by lazy {
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        (dir?.let(::File) ?: InstrumentationRegistry.getInstrumentation().context.externalMediaDirs.first()).apply { mkdirs() }
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
