package com.wa.beastclient.ui.screens

/** The bottom-most visible chat row, as the reading-position keeper sees it (#415, #473). */
internal data class ReadingAnchor(
    val key: Any?,
    /** Full height of the row in px. */
    val size: Int,
    /** How far the row's bottom sits below the bottom edge of the list, in px. */
    val offset: Int,
    /** Height of the list area messages can show in, in px. */
    val visibleHeight: Int
)

/**
 * How far to scroll the bottom-anchored chat list after its bottom row changed height
 * from [previousSize] to [newSize], so the reader doesn't lose their place. Positive values
 * scroll toward older messages (the content moves down on screen).
 *
 * - Reading inside the row (its top edge was already at or above the top of the list):
 *   keep that top edge still, for growth and shrink alike.
 * - The row still fit on screen: follow it, like before, until its top reaches the top of
 *   the list; from then on the top stays put and new text runs on below. This is what
 *   WhatsApp does while Meta AI writes a long answer.
 *
 * Never scrolls past the newest message (the result never pushes [offset] below zero).
 */
internal fun readingPositionCorrection(
    previousSize: Int,
    newSize: Int,
    offset: Int,
    visibleHeight: Int
): Int {
    if (newSize == previousSize || visibleHeight <= 0) return 0
    val previousTop = previousSize - offset
    val newTop = newSize - offset
    val correction = when {
        previousTop >= visibleHeight -> newSize - previousSize
        newTop > visibleHeight -> newTop - visibleHeight
        else -> 0
    }
    return maxOf(correction, -offset)
}
