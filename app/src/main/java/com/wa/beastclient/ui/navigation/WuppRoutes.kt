package com.wa.beastclient.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation 3 routes for Wupp's top-level authenticated experience.
 */
@Serializable
sealed interface WuppRoute : NavKey {
    @Serializable
    data object Home : WuppRoute

    @Serializable
    data class Chat(val chatJid: String) : WuppRoute

    @Serializable
    data class ContactInfo(val chatJid: String) : WuppRoute
}

/**
 * Pure back-stack transition helpers operating on any [MutableList] of [NavKey]
 * (both Navigation 3's `NavBackStack` at runtime and plain lists in JVM unit tests).
 */
object WuppBackStackOps {

    fun resetToHome(backStack: MutableList<NavKey>) {
        if (backStack.size == 1 && backStack.firstOrNull() == WuppRoute.Home) return
        backStack.clear()
        backStack.add(WuppRoute.Home)
    }

    /**
     * Opens [chatJid] on top of [WuppRoute.Home], replacing any previous chat/contact-info
     * stack so pressing Back from a chat always returns cleanly to Home.
     */
    fun openChat(backStack: MutableList<NavKey>, chatJid: String) {
        val clean = chatJid.trim()
        if (clean.isEmpty()) return
        val target = WuppRoute.Chat(clean)
        if (backStack.size == 2 && backStack[0] == WuppRoute.Home && backStack[1] == target) {
            return
        }
        backStack.clear()
        backStack.add(WuppRoute.Home)
        backStack.add(target)
    }

    /**
     * Pushes [WuppRoute.ContactInfo] on top of the current route (Home or Chat),
     * avoiding duplicate consecutive ContactInfo entries.
     */
    fun openContactInfo(backStack: MutableList<NavKey>, chatJid: String) {
        val clean = chatJid.trim()
        if (clean.isEmpty()) return
        if (backStack.isEmpty()) {
            backStack.add(WuppRoute.Home)
        }
        val target = WuppRoute.ContactInfo(clean)
        when (val top = backStack.lastOrNull()) {
            target -> return
            is WuppRoute.ContactInfo -> backStack[backStack.lastIndex] = target
            else -> backStack.add(target)
        }
    }

    /**
     * Pops the top entry while always preserving [WuppRoute.Home] as the root.
     */
    fun popBack(backStack: MutableList<NavKey>): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }

    fun activeChatJid(backStack: List<NavKey>): String? =
        (backStack.lastOrNull() as? WuppRoute.Chat)?.chatJid

    fun hasActiveConversationRoute(backStack: List<NavKey>): Boolean =
        backStack.any { it is WuppRoute.Chat || it is WuppRoute.ContactInfo }
}
