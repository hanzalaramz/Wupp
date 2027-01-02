package com.wa.beastclient.ui.components

import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow

/*
 * How much of a list Compose prepares before it scrolls in, and keeps after it scrolled out. By
 * default it goes a row or two ahead, which a fast swipe outruns, and keeps nothing behind.
 *
 * Rows are built in the spare time between frames, and only once you scroll: filling this while
 * a list just opened would compete with the screen sliding in. Compose also keeps asking for
 * time on every frame when a row costs more than one, so an idle list shouldn't start it.
 *
 * A row built ahead isn't on screen yet: it sends no read receipt and plays nothing.
 */

/** A chat. One photo or long text can take half the screen, so this goes further ahead. */
internal val ChatListWindow = LazyLayoutCacheWindow(
    aheadFraction = 0.75f,
    behindFraction = 0.25f,
    isNonScrollCachingEnabled = false
)

/** Chats, calls, contacts, settings and search results. */
internal val ListWindow = LazyLayoutCacheWindow(
    aheadFraction = 0.5f,
    behindFraction = 0.25f,
    isNonScrollCachingEnabled = false
)
