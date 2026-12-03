package com.wa.beastclient.core.audio

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * One background thread for talking to the phone's audio service: call mode, speaker and
 * earpiece routing, audio focus, ringtone and vibration.
 *
 * Those calls go to a system process and can hang for seconds when it's busy (for example
 * while Android sets up a call at the same moment). On the main thread that froze the call
 * screen until Android showed "app not responding" (#459). Here a slow answer only delays
 * the audio change; the screen keeps working.
 *
 * Work runs in the order it was posted, so "start call audio" always lands before "stop".
 */
internal object AudioServiceThread {
    private val thread = HandlerThread("wupp-audio-service", Process.THREAD_PRIORITY_AUDIO).apply { start() }

    val handler: Handler = Handler(thread.looper)

    val executor: Executor = Executor { runnable -> handler.post(runnable) }

    fun isCurrent(): Boolean = Looper.myLooper() == thread.looper

    /** Runs [block] on the audio thread: right away if already there, otherwise queued. */
    fun post(block: () -> Unit) {
        if (isCurrent()) block() else handler.post(block)
    }

    /**
     * Waits until everything posted so far has run, at most [timeoutMs]. For background threads
     * that must not start before the call's audio mode is set (the microphone, so the phone's
     * echo cancelling applies). Never blocks the main thread: there it returns false at once.
     */
    fun awaitIdle(timeoutMs: Long): Boolean {
        if (isCurrent()) return true
        if (Looper.myLooper() == Looper.getMainLooper()) return false
        val latch = CountDownLatch(1)
        handler.post { latch.countDown() }
        return latch.await(timeoutMs, TimeUnit.MILLISECONDS)
    }
}
