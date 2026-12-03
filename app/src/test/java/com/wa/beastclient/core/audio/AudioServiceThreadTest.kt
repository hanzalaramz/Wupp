package com.wa.beastclient.core.audio

import android.app.Application
import android.os.Looper
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AudioServiceThreadTest {

    @Test
    fun runsAudioWorkOffTheMainThreadInOrder() {
        val seen = Collections.synchronizedList(mutableListOf<String>())
        val ranOnMain = AtomicBoolean(true)
        val idle = AtomicBoolean(false)
        val caller = Thread {
            AudioServiceThread.post {
                ranOnMain.set(Looper.myLooper() == Looper.getMainLooper())
                seen.add("start call audio")
            }
            AudioServiceThread.post { seen.add("stop call audio") }
            idle.set(AudioServiceThread.awaitIdle(2_000))
        }
        caller.start()
        caller.join(5_000)

        assertTrue(idle.get())
        assertFalse(ranOnMain.get())
        assertEquals(listOf("start call audio", "stop call audio"), seen.toList())
    }

    @Test
    fun neverBlocksTheMainThread() {
        // Robolectric runs tests on the main thread: waiting here must return at once.
        val started = System.nanoTime()
        assertFalse(AudioServiceThread.awaitIdle(5_000))
        assertTrue(System.nanoTime() - started < 1_000_000_000L)
    }
}
