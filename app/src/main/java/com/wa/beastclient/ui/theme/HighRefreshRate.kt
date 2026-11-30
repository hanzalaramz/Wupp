package com.wa.beastclient.ui.theme

import android.app.Activity
import android.os.Build

/** Plain description of a display mode, so the choice below can be tested without Android. */
data class DisplayModeInfo(
    val id: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

/**
 * Picks the mode with the same resolution as [current] and the highest refresh rate.
 * Returns null when nothing is better than the current mode (so we leave the system alone).
 */
fun pickHighestRefreshMode(current: DisplayModeInfo, modes: List<DisplayModeInfo>): DisplayModeInfo? {
    val best = modes
        .filter { it.width == current.width && it.height == current.height }
        .maxByOrNull { it.refreshRate }
        ?: return null
    return best.takeIf { it.refreshRate > current.refreshRate + 0.5f && it.id != current.id }
}

/**
 * True when a previously stored preferred mode no longer fits the current display size
 * (for example after a resolution change), so it should be cleared.
 */
fun shouldClearStoredMode(current: DisplayModeInfo, storedModeId: Int, modes: List<DisplayModeInfo>): Boolean {
    if (storedModeId == 0) return false
    val stored = modes.firstOrNull { it.id == storedModeId } ?: return true
    return stored.width != current.width || stored.height != current.height
}

/**
 * Asks the system to run this window at the highest refresh rate the screen supports at its
 * current resolution. When [enabled] is false the system default is restored.
 */
fun applyHighRefreshRate(activity: Activity, enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    runCatching {
        val window = activity.window
        val attrs = window.attributes
        if (!enabled) {
            if (attrs.preferredDisplayModeId != 0) {
                attrs.preferredDisplayModeId = 0
                window.attributes = attrs
            }
            return
        }
        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        } ?: return
        val toInfo = { m: android.view.Display.Mode ->
            DisplayModeInfo(m.modeId, m.physicalWidth, m.physicalHeight, m.refreshRate)
        }
        val current = toInfo(display.mode)
        val all = display.supportedModes.map(toInfo)
        val target = pickHighestRefreshMode(current, all)
        if (target == null) {
            if (shouldClearStoredMode(current, attrs.preferredDisplayModeId, all)) {
                attrs.preferredDisplayModeId = 0
                window.attributes = attrs
            }
            return
        }
        if (attrs.preferredDisplayModeId != target.id) {
            attrs.preferredDisplayModeId = target.id
            window.attributes = attrs
        }
    }
}
