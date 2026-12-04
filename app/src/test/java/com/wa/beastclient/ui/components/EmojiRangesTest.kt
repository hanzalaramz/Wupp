package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiRangesTest {

    private fun spans(text: String) = emojiRanges(text).map { text.substring(it.first, it.last + 1) }

    @Test
    fun findsEmojiInsideText() {
        assertEquals(listOf("😂"), spans("haha 😂 ok"))
        assertEquals(listOf("👍🏽", "🎉"), spans("nice 👍🏽 and 🎉!"))
    }

    @Test
    fun keepsCombinedEmojiWhole() {
        assertEquals(listOf("👨‍👩‍👧"), spans("family 👨‍👩‍👧"))
        assertEquals(listOf("🇸🇦"), spans("from 🇸🇦"))
        assertEquals(listOf("1️⃣"), spans("step 1️⃣"))
        assertEquals(listOf("❤️‍🔥"), spans("❤️‍🔥"))
        assertEquals(listOf("🏴󠁧󠁢󠁥󠁮󠁧󠁿"), spans("🏴󠁧󠁢󠁥󠁮󠁧󠁿 fan"))
    }

    @Test
    fun neighbouringEmojiMergeIntoOneRange() {
        assertEquals(listOf("😂😂🔥"), spans("😂😂🔥"))
    }

    @Test
    fun textSymbolsStayTextUnlessMarkedAsEmoji() {
        assertEquals(emptyList<String>(), spans("© 2026 Wupp™ ↔ ❤ 10 # tag"))
        assertEquals(listOf("❤️"), spans("love ❤️"))
        assertEquals(listOf("☀️"), spans("☀️ day"))
    }

    @Test
    fun plainTextAndLoneRegionalIndicatorHaveNone() {
        assertEquals(emptyList<String>(), spans("hello world 123"))
        assertEquals(emptyList<String>(), spans("🇸 alone"))
        assertEquals(emptyList<String>(), spans(""))
    }
}
