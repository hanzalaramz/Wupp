package com.wa.beastclient.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * Wupp's own 12x12 pixel icon set. Each icon is a hand-drawn grid ('#' = on) turned into
 * square vector cells, so it stays crisp at any size and takes the usual tint.
 */
internal object PixelIcons {

    fun forName(name: String): ImageVector? {
        val key = name.removePrefix("AutoMirrored.").removePrefix("Rounded.")
        return when (key) {
            "Chat", "ChatBubble", "ChatBubbleOutline", "MarkChatRead", "MarkChatUnread" -> chat
            "Person", "Face", "ManageAccounts", "PersonAdd" -> person
            "AccountCircle" -> account
            "Groups", "Group" -> groups
            "Call", "Phone", "PhoneInTalk" -> call
            "Videocam" -> video
            "Search" -> search
            "Add" -> add
            "Close", "Clear" -> close
            "Check", "Done" -> check
            "CheckCircle", "CheckCircleOutline" -> checkCircle
            "ArrowBack" -> arrowBack
            "ArrowForward" -> arrowForward
            "KeyboardArrowRight", "ChevronRight" -> chevronRight
            "KeyboardArrowLeft", "ChevronLeft" -> chevronLeft
            "KeyboardArrowDown", "ExpandMore" -> chevronDown
            "KeyboardArrowUp", "ExpandLess" -> chevronUp
            "MoreVert" -> moreVert
            "MoreHoriz" -> moreHoriz
            "Settings", "Tune" -> gear
            "Notifications" -> bell
            "NotificationsOff" -> bellOff
            "Lock", "LockOpen" -> lock
            "Shield", "Security", "AdminPanelSettings" -> shield
            "Visibility" -> eye
            "VisibilityOff" -> eyeOff
            "Edit" -> pencil
            "Delete", "DeleteOutline", "DeleteSweep" -> bin
            "Star" -> starFilled
            "StarOutline", "StarBorder" -> star
            "Archive", "Unarchive" -> archive
            "PushPin" -> pin
            "Mic" -> mic
            "Send" -> send
            "Image", "Wallpaper", "PhotoSizeSelectActual", "PhotoLibrary", "Collections", "PermMedia" -> image
            "PhotoCamera", "CameraAlt" -> camera
            "Schedule", "AccessTime", "History" -> clock
            "Info" -> info
            "Warning" -> warning
            "Download", "CloudDownload" -> download
            "ContentCopy" -> copy
            "Favorite" -> heartFilled
            "FavoriteBorder" -> heart
            "EmojiEmotions", "SentimentSatisfiedAlt", "AddReaction" -> smile
            "Campaign" -> megaphone
            "PlayArrow" -> play
            "Pause" -> pause
            "Description", "InsertDriveFile", "FileOpen" -> document
            "Hub" -> hub
            "DataUsage" -> updates
            "Dialpad" -> dialpad
            "CallMade" -> callMade
            "CallReceived" -> callReceived
            "QrCode2", "QrCodeScanner" -> qr
            "Block" -> block
            "GraphicEq" -> wave
            else -> null
        }
    }

    private fun build(name: String, rows: List<String>, autoMirror: Boolean = false): ImageVector {
        val cell = 2f
        val path = PathBuilder()
        rows.forEachIndexed { y, row ->
            var x = 0
            while (x < row.length) {
                if (row[x] != '#') {
                    x++
                    continue
                }
                val start = x
                while (x < row.length && row[x] == '#') x++
                path.moveTo(start * cell, y * cell)
                path.lineTo(x * cell, y * cell)
                path.lineTo(x * cell, (y + 1) * cell)
                path.lineTo(start * cell, (y + 1) * cell)
                path.close()
            }
        }
        return ImageVector.Builder(
            name = "Pixel.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror
        ).addPath(pathData = path.nodes, fill = SolidColor(Color.Black)).build()
    }

    private fun grid(text: String): List<String> =
        text.trimIndent().lines().map { it.padEnd(12, '.').take(12) }.let { rows ->
            (rows + List((12 - rows.size).coerceAtLeast(0)) { "............" }).take(12)
        }

    private fun List<String>.flipH(): List<String> = map { it.reversed() }
    private fun List<String>.flipV(): List<String> = reversed()
    private fun List<String>.transpose(): List<String> =
        List(12) { x -> String(CharArray(12) { y -> this[y][x] }) }

    private fun List<String>.overlay(other: List<String>): List<String> =
        mapIndexed { y, row ->
            String(CharArray(12) { x -> if (row[x] == '#' || other[y][x] == '#') '#' else '.' })
        }

    /** Diagonal bar from top-left to bottom-right, for "off" variants. */
    private val slash = List(12) { y -> String(CharArray(12) { x -> if (x == y && y in 1..10) '#' else '.' }) }

    private fun pix(name: String, autoMirror: Boolean = false, rows: () -> List<String>) =
        lazy { build(name, rows(), autoMirror) }

    private val chatRows = grid(
        """
        ............
        .##########.
        #..........#
        #.########.#
        #..........#
        #.#####....#
        #..........#
        .##.#######.
        ..##........
        ...#........
        """
    )
    private val chevronRightRows = grid(
        """
        ............
        ....#.......
        ....##......
        .....##.....
        ......##....
        .......##...
        .......##...
        ......##....
        .....##.....
        ....##......
        ....#.......
        """
    )
    private val arrowBackRows = grid(
        """
        ............
        ............
        ....#.......
        ...##.......
        ..##........
        .##########.
        .##########.
        ..##........
        ...##.......
        ....#.......
        """
    )
    private val moreVertRows = grid(
        """
        ............
        .....##.....
        .....##.....
        ............
        ............
        .....##.....
        .....##.....
        ............
        ............
        .....##.....
        .....##.....
        """
    )
    private val bellRows = grid(
        """
        ............
        .....##.....
        ....####....
        ...#....#...
        ...#....#...
        ...#....#...
        ..#......#..
        ..#......#..
        .##########.
        ............
        ....####....
        """
    )
    private val eyeRows = grid(
        """
        ............
        ............
        ....####....
        ..##....##..
        .#...##...#.
        #...####...#
        #...####...#
        .#...##...#.
        ..##....##..
        ....####....
        """
    )
    private val callMadeRows = grid(
        """
        ............
        ....######..
        .........#..
        ........##..
        .......#.#..
        ......#..#..
        .....#......
        ....#.......
        ...#........
        ..#.........
        """
    )

    private val chat by pix("Chat") { chatRows }
    private val person by pix("Person") {
        grid(
            """
            ............
            ....####....
            ...#....#...
            ...#....#...
            ...#....#...
            ....####....
            ............
            ..########..
            .#........#.
            .#........#.
            .##########.
            """
        )
    }
    private val account by pix("Account") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#...##...#.
            .#..####..#.
            .#...##...#.
            .#........#.
            .#..####..#.
            ..##....##..
            ...######...
            """
        )
    }
    private val groups by pix("Groups") {
        grid(
            """
            ............
            .###....###.
            #...#..#...#
            #...#..#...#
            .###....###.
            ............
            .####..####.
            #....##....#
            #..........#
            ############
            """
        )
    }
    private val call by pix("Call") {
        grid(
            """
            ............
            .###........
            .#.#........
            .#.#........
            .#..#.......
            ..#..#......
            ...#..#.....
            ....#..##.#.
            .....#...#.#
            ......##...#
            ........###.
            """
        )
    }
    private val video by pix("Video") {
        grid(
            """
            ............
            ............
            .#######....
            .#.....#..#.
            .#.....#.##.
            .#.....####.
            .#.....####.
            .#.....#.##.
            .#.....#..#.
            .#######....
            """
        )
    }
    private val search by pix("Search") {
        grid(
            """
            ............
            ..####......
            .#....#.....
            #......#....
            #......#....
            #......#....
            .#....#.....
            ..####.#....
            ........#...
            .........#..
            ..........#.
            """
        )
    }
    private val add by pix("Add") {
        grid(
            """
            ............
            .....##.....
            .....##.....
            .....##.....
            .....##.....
            .##########.
            .##########.
            .....##.....
            .....##.....
            .....##.....
            .....##.....
            """
        )
    }
    private val close by pix("Close") {
        grid(
            """
            ............
            .##......##.
            ..##....##..
            ...##..##...
            ....####....
            .....##.....
            .....##.....
            ....####....
            ...##..##...
            ..##....##..
            .##......##.
            """
        )
    }
    private val check by pix("Check") {
        grid(
            """
            ............
            ............
            ..........##
            .........##.
            ........##..
            .##....##...
            ..##..##....
            ...####.....
            ....##......
            """
        )
    }
    private val checkCircle by pix("CheckCircle") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#.......##.
            .#......#.#.
            .#.#...#..#.
            .#..#.#...#.
            .#...#....#.
            ..#......#..
            ...######...
            """
        )
    }
    private val arrowBack by pix("ArrowBack", autoMirror = true) { arrowBackRows }
    private val arrowForward by pix("ArrowForward", autoMirror = true) { arrowBackRows.flipH() }
    private val chevronRight by pix("ChevronRight", autoMirror = true) { chevronRightRows }
    private val chevronLeft by pix("ChevronLeft", autoMirror = true) { chevronRightRows.flipH() }
    private val chevronDown by pix("ChevronDown") { chevronRightRows.transpose() }
    private val chevronUp by pix("ChevronUp") { chevronRightRows.transpose().flipV() }
    private val moreVert by pix("MoreVert") { moreVertRows }
    private val moreHoriz by pix("MoreHoriz") { moreVertRows.transpose() }
    private val gear by pix("Gear") {
        grid(
            """
            ............
            .....##.....
            ..#.####.#..
            ...######...
            ..###..###..
            ####....####
            ####....####
            ..###..###..
            ...######...
            ..#.####.#..
            .....##.....
            """
        )
    }
    private val bell by pix("Bell") { bellRows }
    private val bellOff by pix("BellOff") { bellRows.overlay(slash) }
    private val lock by pix("Lock") {
        grid(
            """
            ............
            ....####....
            ...#....#...
            ...#....#...
            ..########..
            ..#......#..
            ..#..##..#..
            ..#..##..#..
            ..#......#..
            ..########..
            """
        )
    }
    private val shield by pix("Shield") {
        grid(
            """
            ............
            .##########.
            .#........#.
            .#........#.
            .#........#.
            .#........#.
            ..#......#..
            ..#......#..
            ...#....#...
            ....#..#....
            .....##.....
            """
        )
    }
    private val eye by pix("Eye") { eyeRows }
    private val eyeOff by pix("EyeOff") { eyeRows.overlay(slash) }
    private val pencil by pix("Pencil") {
        grid(
            """
            ............
            .........##.
            ........#..#
            .......#..#.
            ......#..#..
            .....#..#...
            ....#..#....
            ...#..#.....
            ..#..#......
            ..#.#.......
            ..##........
            """
        )
    }
    private val bin by pix("Bin") {
        grid(
            """
            ............
            ....####....
            .##########.
            ............
            ..########..
            ..#.#..#.#..
            ..#.#..#.#..
            ..#.#..#.#..
            ..#.#..#.#..
            ..#......#..
            ...######...
            """
        )
    }
    private val starFilled by pix("StarFilled") {
        grid(
            """
            ............
            .....##.....
            .....##.....
            ....####....
            ############
            .##########.
            ..########..
            ...######...
            ...##..##...
            ..##....##..
            ..#......#..
            """
        )
    }
    private val star by pix("Star") {
        grid(
            """
            ............
            .....##.....
            ....#..#....
            ....#..#....
            #####..#####
            .#........#.
            ..#......#..
            ...#....#...
            ..#..##..#..
            ..#.#..#.#..
            .##......##.
            """
        )
    }
    private val archive by pix("Archive") {
        grid(
            """
            ............
            .##########.
            .#........#.
            .##########.
            ..#......#..
            ..#.####.#..
            ..#......#..
            ..#......#..
            ..#......#..
            ..########..
            """
        )
    }
    private val pin by pix("Pin") {
        grid(
            """
            ............
            ...######...
            ....#..#....
            ....#..#....
            ....#..#....
            ...#....#...
            ..########..
            .....##.....
            .....##.....
            .....##.....
            .....#......
            """
        )
    }
    private val mic by pix("Mic") {
        grid(
            """
            ............
            .....##.....
            ....####....
            ....####....
            ....####....
            ....####....
            .##.####.##.
            ..#..##..#..
            ...##..##...
            .....##.....
            ....####....
            """
        )
    }
    private val send by pix("Send", autoMirror = true) {
        grid(
            """
            #...........
            .##.........
            .#.##.......
            .#...##.....
            .#.....##...
            .#######.##.
            .#.....##...
            .#...##.....
            .#.##.......
            .##.........
            #...........
            """
        )
    }
    private val image by pix("Image") {
        grid(
            """
            ............
            .##########.
            .#........#.
            .#.....##.#.
            .#.....##.#.
            .#........#.
            .#...#....#.
            .#..###.#.#.
            .#.#####.##.
            .##########.
            """
        )
    }
    private val camera by pix("Camera") {
        grid(
            """
            ............
            ....####....
            .##########.
            .#........#.
            .#..####..#.
            .#.#....#.#.
            .#.#....#.#.
            .#..####..#.
            .#........#.
            .##########.
            """
        )
    }
    private val clock by pix("Clock") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#...#....#.
            .#...#....#.
            .#...###..#.
            .#........#.
            .#........#.
            ..#......#..
            ...######...
            """
        )
    }
    private val info by pix("Info") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#...##...#.
            .#........#.
            .#...##...#.
            .#...##...#.
            .#...##...#.
            ..#......#..
            ...######...
            """
        )
    }
    private val warning by pix("Warning") {
        grid(
            """
            ............
            .....##.....
            ....#..#....
            ....#..#....
            ...#.##.#...
            ...#.##.#...
            ..#..##..#..
            ..#......#..
            .#...##...#.
            .#........#.
            ############
            """
        )
    }
    private val download by pix("Download") {
        grid(
            """
            ............
            .....##.....
            .....##.....
            .....##.....
            .....##.....
            ..#..##..#..
            ...#.##.#...
            ....####....
            .....##.....
            ............
            .##########.
            """
        )
    }
    private val copy by pix("Copy") {
        grid(
            """
            ............
            ....#######.
            ....#.....#.
            .######...#.
            .#....#...#.
            .#....#...#.
            .#....#####.
            .#....#.....
            .#....#.....
            .######.....
            """
        )
    }
    private val heartFilled by pix("HeartFilled") {
        grid(
            """
            ............
            ............
            ..##....##..
            .####..####.
            ############
            ############
            .##########.
            ..########..
            ...######...
            ....####....
            .....##.....
            """
        )
    }
    private val heart by pix("Heart") {
        grid(
            """
            ............
            ............
            ..##....##..
            .#..#..#..#.
            #....##....#
            #..........#
            .#........#.
            ..#......#..
            ...#....#...
            ....#..#....
            .....##.....
            """
        )
    }
    private val smile by pix("Smile") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#........#.
            .#..#..#..#.
            .#........#.
            .#.#....#.#.
            .#..####..#.
            ..#......#..
            ...######...
            """
        )
    }
    private val megaphone by pix("Megaphone") {
        grid(
            """
            ............
            .........#..
            .......###..
            .....##..#..
            .####....#.#
            .#.......#.#
            .#.......#.#
            .####....#.#
            ..#..##..#..
            ..#....###..
            ..##.....#..
            """
        )
    }
    private val play by pix("Play", autoMirror = true) {
        grid(
            """
            ............
            ..##........
            ..####......
            ..######....
            ..########..
            ..#########.
            ..#########.
            ..########..
            ..######....
            ..####......
            ..##........
            """
        )
    }
    private val pause by pix("Pause") {
        grid(
            """
            ............
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            ..###..###..
            """
        )
    }
    private val document by pix("Document") {
        grid(
            """
            ............
            ..######....
            ..#....##...
            ..#....#.#..
            ..#....####.
            ..#.......#.
            ..#.#####.#.
            ..#.......#.
            ..#.#####.#.
            ..#.......#.
            ..#########.
            """
        )
    }
    private val hub by pix("Hub") {
        grid(
            """
            ............
            ....####....
            ....####....
            .....##.....
            .....##.....
            ....#..#....
            ...#....#...
            ..#......#..
            ####....####
            ####....####
            """
        )
    }
    private val updates by pix("Updates") {
        grid(
            """
            ............
            ...####.....
            ..#.....#...
            .#.......#..
            .#...##...#.
            .#..####..#.
            .#..####..#.
            .#...##...#.
            ..#......#..
            ...######...
            """
        )
    }
    private val dialpad by pix("Dialpad") {
        grid(
            """
            ............
            .##..##..##.
            .##..##..##.
            ............
            .##..##..##.
            .##..##..##.
            ............
            .##..##..##.
            .##..##..##.
            ............
            .....##.....
            .....##.....
            """
        )
    }
    private val callMade by pix("CallMade", autoMirror = true) { callMadeRows }
    private val callReceived by pix("CallReceived", autoMirror = true) { callMadeRows.flipH().flipV() }
    private val qr by pix("Qr") {
        grid(
            """
            ............
            .###.#..###.
            .#.#..#.#.#.
            .###.#..###.
            .....##.....
            .#.##..#.#..
            ..#..##..#..
            .###..#.#...
            .#.#.#.##.#.
            .###..#..##.
            """
        )
    }
    private val block by pix("Block") {
        grid(
            """
            ............
            ...######...
            ..#......#..
            .#......##..
            .#.....#..#.
            .#....#...#.
            .#...#....#.
            .#..#.....#.
            ..##.....#..
            ...######...
            """
        )
    }
    private val wave by pix("Wave") {
        grid(
            """
            ............
            .......#....
            ...#...#....
            ...#...#..#.
            .#.#.#.#..#.
            .#.#.#.#.##.
            .#.#.#.#.##.
            .#.#.#.#..#.
            ...#...#..#.
            ...#...#....
            .......#....
            """
        )
    }
}
