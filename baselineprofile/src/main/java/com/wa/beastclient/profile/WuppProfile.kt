package com.wa.beastclient.profile

import android.graphics.Point
import android.os.SystemClock
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.SearchCondition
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
    fun chatList() = rule.collect(packageName = app, maxIterations = 2, stableIterations = 1) {
        openWupp()
        step("chat list")
        repeat(4) { swipeUp() }
        findUpwards(By.textStartsWith("Unread"), "the Unread filter").click()
        phone.waitForIdle()
        step("unread")
        tap(By.text("All"), "the All filter")

        tap(By.text("Search chats or contacts…"), "the search box")
        type("tent")
        step("search")
        swipeUp()
        // The tabs are still there behind the search page, so wait for its text box to go.
        backUntil(Until.gone(TEXT_BOX), "a way out of search")

        for (tab in listOf("Updates", "Communities", "Calls")) {
            tap(By.text(tab), "the $tab tab")
            step(tab)
            if (tab == "Updates") {
                tap(By.text("Sara Lind"), "a status")
                step("status")
                backTo(By.text("Updates"), "the tabs")
            }
            swipeUp()
            swipeDown()
        }
    }

    @Test
    fun settings() = rule.collect(packageName = app, maxIterations = 2, stableIterations = 1) {
        openWupp()
        tap(By.text("You"), "the You tab")
        step("settings")
        repeat(4) { swipeUp() }
        repeat(4) { swipeDown() }
    }

    @Test
    fun chat() = rule.collect(packageName = app, maxIterations = 2, stableIterations = 1) {
        openWupp()
        tap(By.text("Weekend trip"), "the group")
        see(By.desc("Attach"), "the message bar")
        step("chat")
        repeat(6) { swipeDown() }
        step("older messages")
        findUpwards(By.desc("Play voice message"), "a voice message").click()
        step("voice message")
        repeat(3) { swipeUp() }
        tap(By.desc("Scroll to latest message"), "the button down to the newest message")
        samples("message")
        see(By.textContains("See you all there"), "a message that just arrived")

        phone.longPress(see(By.textContains("See you all there"), "the newest message"))
        see(By.text("Copy"), "the message menu")
        step("message menu")
        backTo(By.desc("Attach"), "the message bar")

        tap(By.desc("Attach"), "the attach button")
        see(By.text("Document"), "the attach tray")
        step("attach tray")
        backTo(By.desc("Attach"), "the message bar")

        tap(By.desc("Sticker"), "the sticker button")
        step("stickers")
        tap(By.desc("Emoji"), "the emoji tab")
        step("emoji")
        backTo(By.desc("Sticker"), "the sticker button")

        type("On my way")
        step("typing")
        backTo(By.text("Updates"), "the tabs")
    }

    @Test
    fun photosAndContact() = rule.collect(packageName = app, maxIterations = 2, stableIterations = 1) {
        openWupp()
        tap(By.text("Sara Lind"), "a chat with one person")
        see(By.desc("Attach"), "the message bar")
        findUpwards(By.desc("Look at this"), "a photo").click()
        phone.waitForIdle()
        step("photo")
        backTo(By.desc("Attach"), "the message bar")
        // Quotes in the chat have the same name, so take the highest one.
        phone.findObjects(By.text("Sara Lind")).minBy { it.visibleBounds.top }.click()
        phone.waitForIdle()
        step("contact")
        repeat(3) { swipeUp() }
        repeat(3) { swipeDown() }
        backTo(By.text("Updates"), "the tabs")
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
        repeat(20) {
            phone.findObject(what)?.let { return it }
            swipeDown()
        }
        missing(name)
    }

    private fun type(text: String) {
        val box = see(TEXT_BOX, "a text box")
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
        phone.swipe(phone.displayWidth / 2, (h * from).toInt(), phone.displayWidth / 2, (h * to).toInt(), 30)
        phone.waitForIdle()
    }

    private fun backTo(what: BySelector, name: String) = backUntil(Until.hasObject(what), name)

    /** Back may only close a keyboard first, so press it until it did what it's for. */
    private fun backUntil(done: SearchCondition<Boolean>, name: String) {
        repeat(4) {
            phone.pressBack()
            phone.waitForIdle()
            if (phone.wait(done, 2_000L)) return
        }
        missing(name)
    }

    private fun missing(name: String): Nothing {
        step("missing $name")
        phone.dumpWindowHierarchy(File(pictures, "missing.xml"))
        error("Can't find $name")
    }

    /** A picture of every step, kept with the recording, to check that it did what it says. */
    private fun step(name: String) {
        // Long enough for the screen to finish sliding or fading in.
        SystemClock.sleep(800)
        phone.takeScreenshot(File(pictures, "${name.replace(' ', '_')}.png"), 0.5f, 80)
    }

    private val pictures: File by lazy {
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        (dir?.let(::File) ?: InstrumentationRegistry.getInstrumentation().context.externalMediaDirs.first()).apply { mkdirs() }
    }

    private companion object {
        const val WAIT_MS = 10_000L
        val TEXT_BOX: BySelector = By.clazz("android.widget.EditText")
    }
}
