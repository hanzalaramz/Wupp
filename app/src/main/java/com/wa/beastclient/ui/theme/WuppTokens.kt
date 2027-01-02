package com.wa.beastclient.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Wupp's text size scale. Use these instead of picking sizes by hand so screens
 * share the same steps and headings stand apart from body text.
 */
object WuppTextSize {
    /** Badges, tiny counters. */
    val Micro = 10.sp
    /** Timestamps, helper text under rows. */
    val Caption = 11.sp
    /** Section labels, chips, secondary row text. */
    val Label = 12.sp
    /** Subtitles and dense list text. */
    val BodySmall = 13.sp
    /** Default body and row titles. */
    val Body = 14.sp
    /** Emphasised body, message text. */
    val BodyLarge = 15.sp
    /** Card and sheet titles. */
    val Title = 16.sp
    /** The name at the top of a chat in Classic style. */
    val ChatName = 17.sp
    /** Top bar and dialog titles. */
    val TitleLarge = 18.sp
    /** Screen headers. */
    val Headline = 20.sp
    /** Big headers, onboarding. */
    val HeadlineLarge = 24.sp
    /** Hero numbers and names. */
    val Display = 28.sp
    /** Largest hero text. */
    val DisplayLarge = 32.sp
}

/** How round chat bubbles are until someone picks their own size. Measured from WhatsApp's chat. */
const val DEFAULT_BUBBLE_RADIUS_DP = 19

/**
 * Wupp's corner radius scale. Small parts get small radii and big surfaces get
 * big ones, instead of every container sharing one rounded rectangle.
 */
object WuppRadius {
    /** Tiny tags and progress tracks. */
    val XSmall = 4.dp
    /** Thumbnails, small chips. */
    val Small = 8.dp
    /** Buttons, inputs, list tiles. */
    val Medium = 12.dp
    /** Cards and grouped settings. */
    val Large = 16.dp
    /** Floating panels and pills. */
    val XLarge = 20.dp
    /** Large cards and media previews. */
    val XXLarge = 24.dp
    /** Bottom sheets and dialogs. */
    val Sheet = 28.dp
}

/**
 * Colors that stay the same in every theme. They are for screens that are always
 * dark (photo and video viewer, status viewer, camera, calls) and for meanings that
 * never change with the theme, like the end-call red. Screens that follow the theme
 * use [LocalWaColors] instead.
 */
object WuppFixedColors {
    /** Green on always-dark screens: send, progress, selected. WhatsApp's dark-mode green. */
    val Accent = Color(0xFF21C063)
    /** Dark ink on top of [Accent] and other bright buttons. */
    val OnAccent = Color(0xFF0C1317)
    /** Background of always-dark screens. */
    val Surface = Color(0xFF0C1317)
    /** Buttons, chips and input fields on top of photos and videos. */
    val Control = Color(0xFF212A30)
    /** End call, recording, offline and not-sent. */
    val Danger = Color(0xFFE53935)
    /** The disc behind a music file's headphones in a chat, like WhatsApp's orange. */
    val MusicFile = Color(0xFFF5A623)
    /** Read and played ticks on always-dark screens. */
    val Seen = Color(0xFF4FB3E8)

    // The photo and video preview before sending, measured from WhatsApp's own screen.
    /** Round buttons along the top, and the Filters pill. */
    val PreviewButton = Color(0xFF090E11)
    /** The HD button while HD is off: a darker disc. */
    val PreviewButtonOff = Color(0xFF030507)
    /** The "Add a caption…" bar. */
    val PreviewCaption = Color(0xFF12181C)
    /** The full-width bar behind the chat name and Send. */
    val PreviewBar = Color(0xFF0A1014)
    /** The chat-name chip on that bar. */
    val PreviewChip = Color(0xFF20272B)
    /** Text on that chip. */
    val PreviewChipText = Color(0xFFEAEDEE)

    /** Home behind elevated chat cards. */
    val CardsBackgroundDark = Color(0xFF101318)
    val CardsBackgroundLight = Color(0xFFF6F7FA)
}

/** Colors used in chats that have no place in the theme's own palette. */
object WuppChatColors {
    /** Names in groups; each person keeps the same one. */
    val SenderNames = listOf(Color(0xFF4FB3E8), Color(0xFFFFB74D), Color(0xFF7CE8A5), Color(0xFFF48FB1))
    /** Sheets opened from a message, in dark mode, with their cards and chips. */
    val SheetDark = Color(0xFF121518)
    val SheetCardDark = Color(0xFF1E2327)
    val ChipDark = Color(0xFF252A2E)
    val ChipSelectedDark = Color(0xFF353C42)
    val CallSheetDark = Color(0xFF14181B)
    /** The text of the message being replied to, in dark mode. */
    val QuoteTextDark = Color(0xFFBDC5CC)
    /** The disc behind the play sign on a small quoted video. */
    val QuotePlayDisc = Color(0x9912171B)
    /** Behind a photo that hasn't loaded yet, top to bottom. */
    val PhotoWaiting = listOf(Color(0xFF1A2228), Color(0xFF0E1418))
    /** The disc behind the download arrow on a photo or video. */
    val PhotoDisc = Color(0x73000000)
    /** "Tap to retry" on a photo or video. */
    val Retry = Color(0xFFFFB74D)
    val ReactionPillDark = Color(0xFF23282C)
    /** The round forward button beside a photo or video. */
    val ForwardButtonDark = Color(0x80141F26)
    val ForwardButtonLight = Color(0xE0FFFFFF)
    /** Labels between messages: the day, notices, and the "unread messages" line with its band. */
    val DayLabelLight = Color(0xFAECF2F6)
    val NoticeDark = Color(0xE60F1318)
    val NoticeLight = Color(0xF0ECF2F6)
    val UnreadBandDark = Color(0x4D0C1317)
    val UnreadBandLight = Color(0x33D9E6EE)
    val UnreadLabelDark = Color(0xEB151E24)
    val UnreadLabelLight = Color(0xF5FFFFFF)
    /** Small buttons under a message: "5 replies", "Not sent". */
    val UnderMessageDark = Color(0xE61E2327)
    val UnderMessageLight = Color(0xF0FFFFFF)
    val WaitingDark = Color(0xCC1E2327)
    val WaitingLight = Color(0xE6FFFFFF)
    /** Behind the time on a sticker. */
    val StickerTimePill = Color(0x66000000)
    /** The letters on the white HD badge. */
    val HdBadgeInk = Color(0xFF121619)
    /** The cards on the sheet of someone in a group, in dark mode. */
    val PersonCardDark = Color(0xFF1F2428)
    /** The reaction bar and menu of a long-pressed message. */
    val MenuGlassDark = Color(0xFF2B2E33)
    val MenuGlassLight = Color(0xFFF8FAFC)
    val MenuTextDark = Color(0xFFF3F5F7)
    val MenuDeleteDark = Color(0xFFD92626)
    val MenuDeleteLight = Color(0xFFD32F2F)
    val MenuIconOnDisc = Color(0xFF14171A)
    /** Short messages that float over the chat ("Forwarding 2 of 5"). */
    val ToastDark = Color(0xED15181C)
    val ToastLight = Color(0xF5FFFFFF)
    /** The warning above a chat with someone new. */
    val Warning = Color(0xFFFFB020)
    /** The message box in light mode. */
    val MessageBoxLight = Color(0xFFE9EDF0)
    /** The attach tray: behind it, its tiles, their line and the names under them. */
    val AttachTrayDark = Color(0xFF0A0C0E)
    val AttachTileDark = Color(0xFF161A1D)
    val AttachTileLight = Color(0xFFF0F3F6)
    val AttachTileLineDark = Color(0xFF23282D)
    val AttachTileLineLight = Color(0xFFE1E6EB)
    val AttachNameDark = Color(0xFFB8C0C7)
}

/** Icon colors for the attach tray. Bright enough for dark and light themes. */
internal object AttachTint {
    val Gallery = Color(0xFF22C55E)
    val Camera = Color(0xFFF43F5E)
    val Document = Color(0xFF8B5CF6)
    val Location = Color(0xFF10B981)
    val Contact = Color(0xFF0EA5E9)
    val Poll = Color(0xFFF59E0B)
    val Audio = Color(0xFFF97316)
    val Schedule = Color(0xFF6366F1)
    val Privacy = Schedule
    val Quality = Color(0xFF22C55E)
    val Scheduled = Color(0xFF0EA5E9)
    val Idle = Color(0xFF8A939B)
}
