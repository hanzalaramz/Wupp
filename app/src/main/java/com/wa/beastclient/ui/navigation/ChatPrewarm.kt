package com.wa.beastclient.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Called with a chat's JID the moment a finger goes down on its row, before the tap
 * finishes. The chat's newest messages start loading from the phone's own database
 * then, so they're ready when the chat slides in. Nothing is sent to WhatsApp.
 */
val LocalChatPrewarm = staticCompositionLocalOf<(String) -> Unit> { {} }
