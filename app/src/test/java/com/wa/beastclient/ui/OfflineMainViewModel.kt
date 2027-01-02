package com.wa.beastclient.ui

import android.app.Application
import com.wa.beastclient.core.update.WuppUpdater

/**
 * The app's real view model for a test, without the look for a new version it starts with. That
 * one goes online, and its answer can land after the test is over and fail the next one.
 */
fun offlineMainViewModel(app: Application): MainViewModel {
    WuppUpdater.isOffline = true
    return MainViewModel(app)
}
