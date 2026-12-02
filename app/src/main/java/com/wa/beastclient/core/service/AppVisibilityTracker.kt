package com.wa.beastclient.core.service

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Knows whether any Wupp screen is on screen (chat, call, bubble…). Used to show the account
 * as online only while Wupp is actually open, like the official app (#119).
 */
object AppVisibilityTracker : Application.ActivityLifecycleCallbacks {
    private var startedActivities = 0

    val isAnyScreenVisible: Boolean get() = startedActivities > 0

    override fun onActivityStarted(activity: Activity) {
        startedActivities++
        if (startedActivities == 1) WaRealtimeService.onAppVisibilityChanged(visible = true)
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        // Rotation stops and restarts the activity; ignore that, it isn't leaving the app.
        if (startedActivities == 0 && !activity.isChangingConfigurations) {
            WaRealtimeService.onAppVisibilityChanged(visible = false)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
