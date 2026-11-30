package com.wa.beastclient.ui.components

/** Vertical positions (in px, inside the chat area) for the reaction bar and the action menu. */
internal data class MessageMenuPlacement(val pillY: Int, val menuY: Int)

/**
 * Works out where the quick-reaction bar and the long-press action menu go around a bubble.
 * The two never overlap. Everything stays between [topSafe] and `overlayH - bottomSafe`.
 *
 * Preferred layout: reactions above the bubble, menu below it. When one side has no room
 * the pair is stacked on the other side of the bubble. For very tall bubbles the pair is
 * stacked and sits over the bubble. A menu taller than the free space is shortened
 * (the caller makes it scroll), see [maxMenuHeightPx].
 */
internal fun placeMessageMenu(
    overlayH: Int,
    bubbleTop: Int,
    bubbleBottom: Int,
    pillH: Int,
    menuH: Int,
    gap: Int,
    topSafe: Int,
    bottomSafe: Int
): MessageMenuPlacement {
    val limit = overlayH - bottomSafe
    val menuHeight = menuH.coerceIn(0, maxMenuHeightPx(overlayH, pillH, gap, topSafe, bottomSafe))
    val menuGap = if (menuHeight > 0) gap else 0
    val stackH = pillH + menuGap + menuHeight

    val pillAboveFits = bubbleTop - gap - pillH >= topSafe
    val menuBelowFits = bubbleBottom + gap + menuHeight <= limit

    val raw = when {
        pillAboveFits && menuBelowFits ->
            MessageMenuPlacement(bubbleTop - gap - pillH, bubbleBottom + gap)

        menuBelowFits -> {
            // Bubble sits near the top of the screen.
            val below = maxOf(bubbleBottom + gap, topSafe)
            if (below + pillH + menuGap + menuHeight <= limit) {
                MessageMenuPlacement(below, below + pillH + menuGap)
            } else {
                val pillY = topSafe
                MessageMenuPlacement(pillY, maxOf(below, pillY + pillH + menuGap))
            }
        }

        pillAboveFits && bubbleTop - gap - stackH >= topSafe -> {
            // Bubble sits near the bottom: both go above it.
            val pillY = bubbleTop - gap - stackH
            MessageMenuPlacement(pillY, pillY + pillH + menuGap)
        }

        else -> {
            // Tall bubble or tight screen: keep the pair together.
            val stackTop = bubbleTop.coerceIn(topSafe, maxOf(topSafe, limit - stackH))
            MessageMenuPlacement(stackTop, stackTop + pillH + menuGap)
        }
    }

    // Final safety net: the menu always ends inside the safe area and the pair never overlaps.
    val menuY = raw.menuY.coerceIn(topSafe, maxOf(topSafe, limit - menuHeight))
    val pillY = minOf(raw.pillY, menuY - menuGap - pillH).coerceAtLeast(topSafe)
    return MessageMenuPlacement(pillY, maxOf(menuY, pillY + pillH + menuGap))
}

/** Tallest the menu may be so that the reaction bar and menu still fit on screen together. */
internal fun maxMenuHeightPx(
    overlayH: Int,
    pillH: Int,
    gap: Int,
    topSafe: Int,
    bottomSafe: Int
): Int = (overlayH - topSafe - bottomSafe - pillH - gap).coerceAtLeast(0)
