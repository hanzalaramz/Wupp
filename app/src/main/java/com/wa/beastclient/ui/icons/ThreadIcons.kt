package com.wa.beastclient.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Wupp's own hairline icon set: 1.6 unit round strokes on a 24 unit grid, drawn by hand for
 * this app. Icons that mean "on" (a filled star, a filled heart) keep a fill so state still reads.
 */
internal object ThreadIcons {

    fun forName(name: String): ImageVector? {
        val key = name.removePrefix("AutoMirrored.").removePrefix("Rounded.")
        return when (key) {
            "Chat", "ChatBubble", "ChatBubbleOutline", "MarkChatRead" -> chat
            "MarkChatUnread" -> chatUnread
            "Groups", "Group" -> groups
            "Person", "Face", "ManageAccounts" -> person
            "AccountCircle" -> accountCircle
            "PersonAdd" -> personAdd
            "Call", "Phone" -> call
            "PhoneInTalk" -> phoneInTalk
            "CallEnd" -> callEnd
            "CallMade" -> callMade
            "CallReceived" -> callReceived
            "CallMissed" -> callMissed
            "Videocam" -> videocam
            "VideocamOff" -> videocamOff
            "Search" -> search
            "Add" -> add
            "Close", "Clear" -> close
            "Check", "Done" -> check
            "DoneAll" -> doneAll
            "CheckCircle" -> checkCircleFilled
            "CheckCircleOutline" -> checkCircle
            "ArrowBack" -> arrowBack
            "ArrowForward" -> arrowForward
            "KeyboardArrowRight", "ChevronRight" -> chevronRight
            "KeyboardArrowLeft", "ChevronLeft" -> chevronLeft
            "KeyboardArrowDown", "ExpandMore" -> chevronDown
            "KeyboardArrowUp", "ExpandLess" -> chevronUp
            "MoreVert" -> moreVert
            "MoreHoriz" -> moreHoriz
            "Settings" -> settings
            "Tune" -> tune
            "Notifications" -> bell
            "NotificationsOff" -> bellOff
            "Lock" -> lock
            "LockOpen" -> lockOpen
            "Shield" -> shield
            "Security", "AdminPanelSettings" -> shieldCheck
            "Visibility" -> eye
            "VisibilityOff" -> eyeOff
            "Edit" -> edit
            "Delete", "DeleteOutline", "DeleteSweep" -> delete
            "Star" -> starFilled
            "StarOutline", "StarBorder" -> star
            "Archive" -> archive
            "Unarchive" -> unarchive
            "PushPin" -> pin
            "Mic" -> mic
            "MicOff" -> micOff
            "Send" -> send
            "Image", "Wallpaper", "PhotoSizeSelectActual" -> image
            "PhotoLibrary", "Collections", "PermMedia" -> gallery
            "PhotoCamera", "CameraAlt" -> camera
            "Schedule", "AccessTime" -> clock
            "History", "Restore" -> history
            "Info" -> info
            "Warning" -> warning
            "Download" -> download
            "CloudDownload" -> cloudDownload
            "Backup" -> cloudUpload
            "ContentCopy" -> copy
            "Share" -> share
            "Palette" -> palette
            "QrCode2" -> qr
            "QrCodeScanner" -> qrScan
            "Link" -> link
            "Favorite" -> heartFilled
            "FavoriteBorder" -> heart
            "EmojiEmotions", "SentimentSatisfiedAlt", "AddReaction" -> smile
            "Campaign" -> megaphone
            "Block" -> block
            "Refresh", "RestartAlt" -> refresh
            "Reply" -> reply
            "Forward" -> forward
            "Undo" -> undo
            "Description", "InsertDriveFile", "FileOpen" -> document
            "Folder", "CreateNewFolder" -> folder
            "PlayArrow" -> play
            "Pause" -> pause
            "Hub" -> hub
            "DataUsage" -> updates
            "Dialpad" -> dialpad
            "LocationOn" -> location
            "Bolt" -> bolt
            "DarkMode", "NightlightRound" -> moon
            "LightMode" -> sun
            "GraphicEq" -> wave
            "AutoAwesome", "AutoFixHigh" -> sparkle
            "Code" -> code
            "PhoneAndroid", "PhoneIphone" -> handset
            else -> null
        }
    }

    private fun build(
        name: String,
        paths: Array<out String>,
        filled: Boolean = false,
        autoMirror: Boolean = false
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = "Thread.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror
        )
        for (d in paths) {
            builder.addPath(
                pathData = addPathNodes(d),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private fun line(name: String, vararg d: String) = lazy { build(name, d) }
    private fun solid(name: String, vararg d: String) = lazy { build(name, d, filled = true) }
    private fun mirrored(name: String, vararg d: String) = lazy { build(name, d, autoMirror = true) }

    private const val RING = "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z"
    private const val BELL = "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z"
    private const val EYE = "M2.5 12S6 5.5 12 5.5S21.5 12 21.5 12S18 18.5 12 18.5S2.5 12 2.5 12z"
    private const val SLASH = "M4 4l16 16"
    private const val CHAT_BODY = "M6.2 16.9A2.5 2.5 0 0 1 4 14.5v-8A2.5 2.5 0 0 1 6.5 4h11A2.5 2.5 0 0 1 20 6.5v8a2.5 2.5 0 0 1-2.5 2.5H10.5l-4.3 3.2z"
    private const val CALL_BODY = "M8.2 3.8L6.1 4a2 2 0 0 0-1.8 2.2a15.5 15.5 0 0 0 13.5 13.5a2 2 0 0 0 2.2-1.8l.2-2.1a1 1 0 0 0-.7-1l-3-1a1 1 0 0 0-1.1.3l-1.3 1.5a11 11 0 0 1-4.6-4.6l1.5-1.3a1 1 0 0 0 .3-1.1l-1-3a1 1 0 0 0-1-.7z"
    private const val CAM_BODY = "M3.5 7.5A1.5 1.5 0 0 1 5 6h9a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 14 18H5a1.5 1.5 0 0 1-1.5-1.5z"
    private const val LOCK_BODY = "M6.5 10.5h11A1.5 1.5 0 0 1 19 12v7a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19v-7a1.5 1.5 0 0 1 1.5-1.5z"
    private const val SHIELD = "M12 3.5L5 6v5.5c0 4.2 3 7.6 7 9c4-1.4 7-4.8 7-9V6z"
    private const val STAR = "M12 3.8l2.5 5.1l5.6.8l-4 4l.9 5.6l-5-2.7l-5 2.7l.9-5.6l-4-4l5.6-.8z"
    private const val HEART = "M12 19.5S3.5 14.6 3.5 8.8A4.3 4.3 0 0 1 12 7a4.3 4.3 0 0 1 8.5 1.8c0 5.8-8.5 10.7-8.5 10.7z"
    private const val CLOUD = "M7 18.5a4.5 4.5 0 0 1-.6-9a6 6 0 0 1 11.4 1.5a3.8 3.8 0 0 1-.8 7.5"
    private const val ARCHIVE_LID = "M3.5 5.5h17V9h-17z"
    private const val ARCHIVE_BOX = "M5 9v9a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 18V9"
    private const val MIC_BODY = "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0z"
    private const val MIC_ARC = "M5.5 11a6.5 6.5 0 0 0 13 0"

    private fun dot(cx: Float, cy: Float, r: Float = 1f): String =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun circle(cx: Float, cy: Float, r: Float): String = dot(cx, cy, r)

    private val chat by line("Chat", CHAT_BODY, "M8.5 9h7", "M8.5 12.3h4.5")
    private val chatUnread by line("ChatUnread", CHAT_BODY, "M8.5 9h4", "M8.5 12.3h4.5", circle(17.5f, 7f, 1.6f))
    private val groups by line(
        "Groups",
        circle(9f, 8.5f, 3f),
        "M3.5 19a5.5 5.5 0 0 1 11 0",
        "M15.5 5.6a3 3 0 0 1 0 5.8",
        "M17 14.2a5.5 5.5 0 0 1 3.5 4.8"
    )
    private val person by line("Person", circle(12f, 8f, 3.5f), "M5 20a7 7 0 0 1 14 0")
    private val accountCircle by line("AccountCircle", RING, circle(12f, 10f, 3f), "M6.8 18.2a6 6 0 0 1 10.4 0")
    private val personAdd by line("PersonAdd", circle(10f, 8f, 3.5f), "M3.5 20a6.5 6.5 0 0 1 13 0", "M19 8v6", "M16 11h6")
    private val call by line("Call", CALL_BODY)
    private val phoneInTalk by line("PhoneInTalk", CALL_BODY, "M14.5 4.5a5 5 0 0 1 5 5", "M14.5 7.8a1.7 1.7 0 0 1 1.7 1.7")
    private val callEnd by line(
        "CallEnd",
        "M3.3 14.2L3 12.4c-.1-.6.2-1.2.8-1.5a18 18 0 0 1 16.4 0c.6.3.9.9.8 1.5l-.3 1.8a1 1 0 0 1-1.1.8l-3-.4a1 1 0 0 1-.8-.8l-.3-1.8a11 11 0 0 0-5 0l-.3 1.8a1 1 0 0 1-.8.8l-3 .4a1 1 0 0 1-1.1-.8z"
    )
    private val callMade by mirrored("CallMade", "M7 17L17 7", "M9.5 7H17v7.5")
    private val callReceived by mirrored("CallReceived", "M17 7L7 17", "M14.5 17H7V9.5")
    private val callMissed by mirrored("CallMissed", "M4 8.5l8 7l8-7", "M4 8.5h4.5", "M4 8.5V13")
    private val videocam by line("Videocam", CAM_BODY, "M15.5 10.5l5-3v9l-5-3")
    private val videocamOff by line("VideocamOff", CAM_BODY, "M15.5 10.5l5-3v9l-5-3", "M3 3l18 18")
    private val search by line("Search", circle(10.5f, 10.5f, 6.5f), "M15.3 15.3L20 20", "M7.8 9.4a3 3 0 0 1 2.2-2.2")
    private val add by line("Add", "M12 5v14", "M5 12h14")
    private val close by line("Close", "M6.5 6.5l11 11", "M17.5 6.5l-11 11")
    private val check by line("Check", "M5 12.5l4.5 4.5L19 7.5")
    private val doneAll by line("DoneAll", "M2.5 12.5L7 17l9.5-9.5", "M11.5 16l1 1L22 7.5")
    private val checkCircle by line("CheckCircle", RING, "M8 12.3l2.7 2.7l5.3-5.5")
    private val checkCircleFilled by lazy {
        ImageVector.Builder(
            name = "Thread.CheckCircleFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = addPathNodes(RING + "M8 12.3l2.7 2.7l5.3-5.5l-1.1-1.1l-4.2 4.4l-1.6-1.6z"),
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        ).build()
    }
    private val arrowBack by mirrored("ArrowBack", "M19 12H5", "M11 6l-6 6l6 6")
    private val arrowForward by mirrored("ArrowForward", "M5 12h14", "M13 6l6 6l-6 6")
    private val chevronRight by mirrored("ChevronRight", "M9.5 6l6 6l-6 6")
    private val chevronLeft by mirrored("ChevronLeft", "M14.5 6l-6 6l6 6")
    private val chevronDown by line("ChevronDown", "M6 9.5l6 6l6-6")
    private val chevronUp by line("ChevronUp", "M6 14.5l6-6l6 6")
    private val moreVert by solid("MoreVert", dot(12f, 5.5f), dot(12f, 12f), dot(12f, 18.5f))
    private val moreHoriz by solid("MoreHoriz", dot(5.5f, 12f), dot(12f, 12f), dot(18.5f, 12f))
    private val settings by line(
        "Settings",
        circle(12f, 12f, 2.2f),
        circle(12f, 12f, 5.4f),
        "M12 2.8v2.4", "M12 18.8v2.4", "M2.8 12h2.4", "M18.8 12h2.4",
        "M5.5 5.5l1.7 1.7", "M16.8 16.8l1.7 1.7", "M5.5 18.5l1.7-1.7", "M16.8 7.2l1.7-1.7"
    )
    private val tune by line("Tune", "M4 7h9", "M17 7h3", "M15 5v4", "M4 17h3", "M11 17h9", "M9 15v4")
    private val bell by line("Bell", BELL, "M10 20.5a2 2 0 0 0 4 0")
    private val bellOff by line("BellOff", BELL, "M10 20.5a2 2 0 0 0 4 0", SLASH)
    private val lock by line("Lock", LOCK_BODY, "M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5", "M12 14.5v2")
    private val lockOpen by line("LockOpen", LOCK_BODY, "M8.5 10.5V8a3.5 3.5 0 0 1 6.8-1.2", "M12 14.5v2")
    private val shield by line("Shield", SHIELD)
    private val shieldCheck by line("ShieldCheck", SHIELD, "M9 12l2.2 2.2l4.3-4.4")
    private val eye by line("Eye", EYE, circle(12f, 12f, 3f))
    private val eyeOff by line(
        "EyeOff",
        "M9.9 5.8A9 9 0 0 1 12 5.5c6 0 9.5 6.5 9.5 6.5a17 17 0 0 1-2.6 3.4",
        "M6.6 7.4A16 16 0 0 0 2.5 12s3.5 6.5 9.5 6.5a9 9 0 0 0 4.6-1.3",
        "M10 10.2a3 3 0 0 0 4 4",
        SLASH
    )
    private val edit by line("Edit", "M4.5 19.5l1-4L15.8 5.2a1.8 1.8 0 0 1 2.5 0l.5.5a1.8 1.8 0 0 1 0 2.5L8.5 18.5z", "M13.8 7.2l3 3")
    private val delete by line(
        "Delete",
        "M4.5 6.5h15",
        "M9.5 6.5V5a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v1.5",
        "M6.5 6.5l.8 12.1a1.5 1.5 0 0 0 1.5 1.4h6.4a1.5 1.5 0 0 0 1.5-1.4l.8-12.1",
        "M10 10.5v6", "M14 10.5v6"
    )
    private val star by line("Star", STAR)
    private val starFilled by solid("StarFilled", STAR)
    private val archive by line("Archive", ARCHIVE_LID, ARCHIVE_BOX, "M10 13h4")
    private val unarchive by line("Unarchive", ARCHIVE_LID, ARCHIVE_BOX, "M12 17v-5", "M10 14l2-2l2 2")
    private val pin by line("Pin", "M9 4h6", "M10 4v5l-3 3.5h10L14 9V4", "M12 12.5V20")
    private val mic by line("Mic", MIC_BODY, MIC_ARC, "M12 17.5V21")
    private val micOff by line("MicOff", MIC_BODY, MIC_ARC, "M12 17.5V21", SLASH)
    private val send by mirrored("Send", "M4 11.5L20 4l-6 16l-2.6-6.8z", "M11.4 13.2L20 4")
    private val image by line(
        "Image",
        "M5.5 4.5h13a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1v-13a1 1 0 0 1 1-1z",
        "M4.5 16l4.5-4.5l4 4l2.5-2.5l4 4",
        circle(15.5f, 8.5f, 1f)
    )
    private val gallery by line(
        "Gallery",
        "M7.5 3h11a2.5 2.5 0 0 1 2.5 2.5v11",
        "M4.5 6.5h12a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-12a1 1 0 0 1-1-1v-12a1 1 0 0 1 1-1z",
        "M3.5 17l4-4l3.5 3.5l2-2l4.5 4.5"
    )
    private val camera by line(
        "Camera",
        "M4.5 7.5h3L9 5h6l1.5 2.5h3a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-15a1 1 0 0 1-1-1v-10a1 1 0 0 1 1-1z",
        circle(12f, 13f, 3.5f)
    )
    private val clock by line("Clock", RING, "M12 7.5V12l3 2")
    private val history by line("History", "M4 12a8 8 0 1 0 2.4-5.7", "M4 4.5V8h3.5", "M12 8v4l2.5 2")
    private val info by line("Info", RING, "M12 11v5.5", "M12 7.8v.2")
    private val warning by line("Warning", "M12 4L2.8 19.5h18.4z", "M12 10v4.5", "M12 17v.2")
    private val download by line("Download", "M12 4v11", "M7 10.5l5 5l5-5", "M5 20h14")
    private val cloudDownload by line("CloudDownload", CLOUD, "M12 11v8", "M9.5 16.5L12 19l2.5-2.5")
    private val cloudUpload by line("CloudUpload", CLOUD, "M12 19v-8", "M9.5 13.5L12 11l2.5 2.5")
    private val copy by line(
        "Copy",
        "M8.5 8.5h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-10a1 1 0 0 1-1-1v-10a1 1 0 0 1 1-1z",
        "M15.5 5v-.5a1 1 0 0 0-1-1h-10a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1H5"
    )
    private val share by line(
        "Share",
        circle(17f, 5.5f, 2.3f), circle(6.5f, 12f, 2.3f), circle(17f, 18.5f, 2.3f),
        "M8.5 10.8l6.5-4", "M8.5 13.2l6.5 4"
    )
    private val palette by line(
        "Palette",
        "M12 3.5a8.5 8.5 0 0 0 0 17c1.3 0 1.8-.9 1.4-1.9c-.5-1.2.3-2.6 1.7-2.6H17a3.5 3.5 0 0 0 3.5-3.5C20.5 7.5 16.7 3.5 12 3.5z",
        "M7.5 11.5h.01", "M9.5 7.8h.01", "M14 7.3h.01", "M16.8 10.5h.01"
    )
    private val qr by line(
        "Qr",
        "M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z",
        "M14 14h2.5v2.5H14z", "M17.5 17.5H20V20h-2.5z", "M14 20h.01", "M20 14h.01"
    )
    private val qrScan by line(
        "QrScan",
        "M4 8V5a1 1 0 0 1 1-1h3", "M16 4h3a1 1 0 0 1 1 1v3",
        "M20 16v3a1 1 0 0 1-1 1h-3", "M8 20H5a1 1 0 0 1-1-1v-3", "M4 12h16"
    )
    private val link by line(
        "Link",
        "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1",
        "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"
    )
    private val heart by line("Heart", HEART)
    private val heartFilled by solid("HeartFilled", HEART)
    private val smile by line("Smile", RING, "M8.5 14a4 4 0 0 0 7 0", "M9 9.8h.01", "M15 9.8h.01")
    private val megaphone by line(
        "Megaphone",
        "M4 10v4a1 1 0 0 0 1 1h2l6 4V5L7 9H5a1 1 0 0 0-1 1z",
        "M16.5 9a4 4 0 0 1 0 6",
        "M19 6.5a7.5 7.5 0 0 1 0 11"
    )
    private val block by line("Block", RING, "M6 6l12 12")
    private val refresh by line("Refresh", "M19.5 12a7.5 7.5 0 1 1-2.2-5.3", "M19.5 4v4h-4")
    private val reply by mirrored("Reply", "M9.5 6.5L4 12l5.5 5.5", "M4 12h9a7 7 0 0 1 7 7")
    private val forward by mirrored("Forward", "M14.5 6.5L20 12l-5.5 5.5", "M20 12h-9a7 7 0 0 0-7 7")
    private val undo by mirrored("Undo", "M9 14L4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 0 11H11")
    private val document by line(
        "Document",
        "M6.5 3.5h7L18 8v11.5a1 1 0 0 1-1 1H6.5a1 1 0 0 1-1-1v-15a1 1 0 0 1 1-1z",
        "M13.5 3.5V8H18", "M8.5 13h7", "M8.5 16.5h5"
    )
    private val folder by line(
        "Folder",
        "M3.5 7A1.5 1.5 0 0 1 5 5.5h4l2 2h8a1.5 1.5 0 0 1 1.5 1.5v8.5A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z"
    )
    private val play by line("Play", "M8 5.5v13l10-6.5z")
    private val pause by line("Pause", "M8.5 5.5v13", "M15.5 5.5v13")
    private val hub by line(
        "Hub",
        circle(12f, 12f, 2.5f), circle(12f, 4.5f, 1.8f), circle(5.5f, 17.5f, 1.8f), circle(18.5f, 17.5f, 1.8f),
        "M12 6.3v3.2", "M7 16.6l3-2", "M17 16.6l-3-2"
    )
    private val updates by line(
        "Updates",
        "M12 3.5a8.5 8.5 0 0 1 8.2 6.3",
        "M20.3 13a8.5 8.5 0 0 1-5.1 6.9",
        "M12 20.5a8.5 8.5 0 0 1-8.3-6.6",
        "M3.7 10.6A8.5 8.5 0 0 1 9 4.1",
        circle(12f, 12f, 3f)
    )
    private val dialpad by solid(
        "Dialpad",
        dot(7f, 5f), dot(12f, 5f), dot(17f, 5f),
        dot(7f, 10f), dot(12f, 10f), dot(17f, 10f),
        dot(7f, 15f), dot(12f, 15f), dot(17f, 15f),
        dot(12f, 20f)
    )
    private val location by line(
        "Location",
        "M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11z",
        circle(12f, 10f, 2.5f)
    )
    private val bolt by line("Bolt", "M13 3L5.5 13.5H12L11 21l7.5-10.5H12z")
    private val moon by line("Moon", "M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10z")
    private val sun by line(
        "Sun",
        circle(12f, 12f, 3.8f),
        "M12 3v2", "M12 19v2", "M3 12h2", "M19 12h2",
        "M5.6 5.6l1.4 1.4", "M17 17l1.4 1.4", "M5.6 18.4L7 17", "M17 7l1.4-1.4"
    )
    private val wave by line("Wave", "M4 10v4", "M8 6.5v11", "M12 9v6", "M16 4.5v15", "M20 10v4")
    private val sparkle by line(
        "Sparkle",
        "M11 3.5l1.6 4.4L17 9.5l-4.4 1.6L11 15.5l-1.6-4.4L5 9.5l4.4-1.6z",
        "M18 15l.7 1.8l1.8.7l-1.8.7L18 20l-.7-1.8l-1.8-.7l1.8-.7z"
    )
    private val code by line("Code", "M8.5 7L3.5 12l5 5", "M15.5 7l5 5l-5 5")
    private val handset by line(
        "Handset",
        "M7.5 3h9A1.5 1.5 0 0 1 18 4.5v15a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 19.5v-15A1.5 1.5 0 0 1 7.5 3z",
        "M11 18h2"
    )
}
