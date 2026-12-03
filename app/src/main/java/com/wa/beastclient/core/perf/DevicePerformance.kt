package com.wa.beastclient.core.perf

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Rough idea of how much drawing work this phone can take without dropping frames.
 *
 * Used to decide whether Smooth mode is on when the user leaves it on "auto": live glass blur
 * re-renders the content under the bars on every scroll frame, which mid and low-end GPUs can't
 * keep up with.
 */
object DevicePerformance {

    enum class Tier { LOW, MID, HIGH }

    const val SMOOTH_AUTO = "auto"
    const val SMOOTH_ON = "on"
    const val SMOOTH_OFF = "off"

    @Volatile
    private var cachedTier: Tier? = null

    /** This phone's tier. Worked out once per process; the hardware doesn't change. */
    fun tier(context: Context): Tier {
        cachedTier?.let { return it }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val tier = classify(
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = am?.isLowRamDevice == true,
            mediaPerformanceClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.VERSION.MEDIA_PERFORMANCE_CLASS
            } else {
                0
            },
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            cpuCores = Runtime.getRuntime().availableProcessors()
        )
        cachedTier = tier
        return tier
    }

    /**
     * Pure rules behind [tier], kept separate so they can be unit tested.
     *
     * - Android's own low-RAM flag, or under ~4 GB, is always LOW.
     * - Phones that declare a media performance class (Android 12+ certified mid/high-end) are
     *   trusted: class 13+ is HIGH, class 12 is MID.
     * - Otherwise RAM and cores decide. Most phones don't declare a class, so a 4–6 GB phone
     *   without one counts as LOW: that's where live blur drops frames.
     */
    fun classify(
        sdkInt: Int,
        isLowRamDevice: Boolean,
        mediaPerformanceClass: Int,
        totalRamMb: Long,
        cpuCores: Int
    ): Tier {
        if (isLowRamDevice) return Tier.LOW
        // totalMem reports a bit less than the marketed size (a "4 GB" phone shows ~3.6 GB).
        if (totalRamMb in 1 until 3_500) return Tier.LOW
        // Live RenderEffect blur needs Android 12 anyway; older phones get the frosted look.
        if (sdkInt < Build.VERSION_CODES.S) return Tier.LOW
        if (mediaPerformanceClass >= Build.VERSION_CODES.TIRAMISU) return Tier.HIGH
        if (mediaPerformanceClass >= Build.VERSION_CODES.S) return Tier.MID
        if (totalRamMb in 1 until 5_500) return Tier.LOW
        if (totalRamMb >= 7_500 && cpuCores >= 8) return Tier.HIGH
        return Tier.MID
    }

    /** Whether Smooth mode is on for this phone with the user's [pref] ("auto", "on" or "off"). */
    fun smoothModeActive(context: Context, pref: String): Boolean =
        resolveSmoothMode(pref, tier(context))

    /** Pure rule behind [smoothModeActive]: "auto" turns it on for LOW phones only. */
    fun resolveSmoothMode(pref: String, tier: Tier): Boolean = when (pref) {
        SMOOTH_ON -> true
        SMOOTH_OFF -> false
        else -> tier == Tier.LOW
    }
}
