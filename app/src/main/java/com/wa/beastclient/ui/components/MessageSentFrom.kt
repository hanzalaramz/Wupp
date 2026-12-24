package com.wa.beastclient.ui.components

import androidx.annotation.StringRes
import com.wa.beastclient.R

/**
 * The kind of app a message was probably sent from (#812).
 *
 * WhatsApp doesn't say this. Each of its apps writes message IDs in its own style, so this is a
 * guess: another app can use any style it likes, and WhatsApp can change them.
 */
internal enum class MessageSentFrom(@StringRes val labelRes: Int) {
    ANDROID(R.string.message_info_sent_from_android),
    IPHONE(R.string.message_info_sent_from_iphone),
    IPAD(R.string.message_info_sent_from_ipad),
    MAC(R.string.message_info_sent_from_mac),
    WINDOWS(R.string.message_info_sent_from_windows),

    /** WhatsApp Web and today's Windows app look the same, and so do most unofficial apps. */
    WEB_OR_DESKTOP(R.string.message_info_sent_from_web_or_desktop),

    /** The same style on your own messages: Wupp uses it too. */
    WUPP_WEB_OR_DESKTOP(R.string.message_info_sent_from_wupp_web_or_desktop);

    companion object {
        /**
         * Null when the style isn't a known one, such as business senders and bots.
         *
         * Styles from table 3 of https://arxiv.org/abs/2607.27510. It ties AC to tablets and A3 to
         * watches, but AC is what ordinary Android phones send too, so all three are just Android.
         */
        fun guess(messageId: String, isFromMe: Boolean): MessageSentFrom? {
            if (!messageId.all { it in '0'..'9' || it in 'A'..'F' }) return null
            return when (messageId.length) {
                32 -> if (messageId.take(2) in ANDROID_PREFIXES) ANDROID else null
                20, 22 -> when {
                    messageId.startsWith("3EB0") -> if (isFromMe) WUPP_WEB_OR_DESKTOP else WEB_OR_DESKTOP
                    messageId.length == 22 -> null
                    messageId.startsWith("3A") -> IPHONE
                    messageId.startsWith("3C") -> IPAD
                    messageId.startsWith("3B") -> MAC
                    messageId.startsWith("3F") -> WINDOWS
                    else -> null
                }
                else -> null
            }
        }

        private val ANDROID_PREFIXES = setOf("A5", "AC", "A3")
    }
}
