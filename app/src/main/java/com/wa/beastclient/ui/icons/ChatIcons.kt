package com.wa.beastclient.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Line icons for the chat screen, from Google's Material Symbols Rounded (Apache License 2.0,
 * https://github.com/google/material-design-icons). The older Material set the app uses elsewhere
 * has no outlined version of these in its rounded style, and no curved forward arrow at all.
 *
 * Their names end like the Material ones, so [WuppIconPack] still swaps them for a pack's own.
 */
internal object ChatIcons {
    /** Marks a name as one of these, see [WuppIconPack.resolve]. */
    const val PREFIX = "Symbols."

    /** A curved single arrow, for "Forwarded". It's [Forward] without its second arrowhead, centered. */
    val ForwardedOnce: ImageVector by lazy {
        symbol(
            "AutoMirrored.Rounded.Forward",
            "M676-494H371q-60 0-99 39t-39 99v126q0 13-8.5 21.5T203-200q-13 0-21.5-8.5T173-230v-126q0-85 56.5-" +
            "141.5T371-554h305L535-696q-9-9-9-21.5t9-21.5q9-9 21-9t21 9l194 194q5 5 7 10t2 11q0 6-2 11t-7 10" +
            "L578-310q-9 9-21.5 9t-21.5-9q-9-9-9.5-21t8.5-21l142-142Z",
            autoMirror = true
        )
    }

    /** A curved double arrow, for the forward button beside photos and for "Forwarded many times". */
    val Forward: ImageVector by lazy {
        symbol(
            "AutoMirrored.Rounded.Forward",
            "M794-524 623-696q-9-9-9-21.5t9-21.5q9-9 21-9t21 9l194 194q5 5 7 10t2 11q0 6-2 11t-7 10L666-310q" +
            "-9 9-21.5 9t-21.5-9q-9-9-9.5-21t8.5-21l172-172Zm-210 30H279q-60 0-99 39t-39 99v126q0 13-8.5 21." +
            "5T111-200q-13 0-21.5-8.5T81-230v-126q0-85 56.5-141.5T279-554h305L443-696q-9-9-9-21.5t9-21.5q9-9" +
            " 21-9t21 9l194 194q5 5 7 10t2 11q0 6-2 11t-7 10L486-310q-9 9-21.5 9t-21.5-9q-9-9-9.5-21t8.5-21l" +
            "142-142Z",
            autoMirror = true
        )
    }

    val Videocam: ImageVector by lazy {
        symbol(
            "Rounded.Videocam",
            "M140-160q-24 0-42-18t-18-42v-520q0-24 18-42t42-18h520q24 0 42 18t18 42v215l134-134q7-7 16.5-3.4" +
            "6T880-649v338q0 9.92-9.5 13.46Q861-294 854-301L720-435v215q0 24-18 42t-42 18H140Zm0-60h520v-520" +
            "H140v520Zm0 0v-520 520Z"
        )
    }

    val Call: ImageVector by lazy {
        symbol(
            "Rounded.Call",
            "M795-120q-116 0-236.5-56T335-335Q232-438 176-558.5T120-795q0-19.29 12.86-32.14Q145.71-840 165-8" +
            "40h140q14 0 24 10t14 25l26.93 125.64Q372-665 369.5-653.5t-10.73 19.73L259-533q26 44 55 82t64 72" +
            "q37 38 78 69.5t86 55.5l95-98q10-11 23.15-15 13.15-4 25.85-2l119 26q15 4 25 16.04 10 12.05 10 26" +
            ".96v135q0 19.29-12.86 32.14Q814.29-120 795-120ZM229-588l81-82-23-110H180q2 42 13.5 88.5T229-588" +
            "Zm369 363q41 19 89 31t93 14v-107l-103-21-79 83ZM229-588Zm369 363Z"
        )
    }

    val PhotoCamera: ImageVector by lazy {
        symbol(
            "Rounded.PhotoCamera",
            "M479.5-267q72.5 0 121.5-49t49-121.5q0-72.5-49-121T479.5-607q-72.5 0-121 48.5t-48.5 121q0 72.5 4" +
            "8.5 121.5t121 49Zm0-60q-47.5 0-78.5-31.5t-31-79q0-47.5 31-78.5t78.5-31q47.5 0 79 31t31.5 78.5q0" +
            " 47.5-31.5 79t-79 31.5ZM140-120q-24 0-42-18t-18-42v-513q0-23 18-41.5t42-18.5h147l55-66q8-11 20-" +
            "16t26-5h184q14 0 26 5t20 16l55 66h147q23 0 41.5 18.5T880-693v513q0 24-18.5 42T820-120H140Zm0-60" +
            "h680v-513H645l-73-87H388l-73 87H140v513Zm340-257Z"
        )
    }

    val AttachFile: ImageVector by lazy {
        symbol(
            "Rounded.AttachFile",
            "M728-326q0 103-72.18 174.5-72.17 71.5-175 71.5Q378-80 305.5-151.5T233-326v-380q0-72.5 51.5-123." +
            "25T408-880q72 0 123.5 50.75T583-706v360q0 42-30 72t-72.5 30q-42.5 0-72.5-29.67-30-29.68-30-72.3" +
            "3v-340q0-12.75 8.68-21.38 8.67-8.62 21.5-8.62 12.82 0 21.32 8.62 8.5 8.63 8.5 21.38v340q0 17 12" +
            ".5 29.5t30.64 12.5q18.14 0 30-12.5T523-346v-360q0-48-33.5-81t-81.71-33q-48.21 0-81.5 33.06T293-" +
            "706v380q0 78 54.97 132T481-140q77.92 0 132.46-54Q668-248 668-326v-360q0-12.75 8.68-21.38 8.67-8" +
            ".62 21.5-8.62 12.82 0 21.32 8.62 8.5 8.63 8.5 21.38v360Z"
        )
    }

    val Mood: ImageVector by lazy {
        symbol(
            "Rounded.EmojiEmotions",
            "M626-533q22.5 0 38.25-15.5T680-587q0-23-15.75-38.5T626-641q-22.5 0-38.25 15.5T572-587q0 23 15.7" +
            "5 38.5T626-533Zm-292 0q22.5 0 38.25-15.5T388-587q0-23-15.75-38.5T334-641q-22.5 0-38.25 15.5T280" +
            "-587q0 23 15.75 38.5T334-533Zm-10 421.5Q251-143 197-197t-85.5-127Q80-397 80-480t31.5-156Q143-70" +
            "9 197-763t127-85.5Q397-880 480-880t156 31.5Q709-817 763-763t85.5 127Q880-563 880-480t-31.5 156Q" +
            "817-251 763-197t-127 85.5Q563-80 480-80t-156-31.5ZM480-480Zm241 241q99-99 99-241t-99-241q-99-99" +
            "-241-99t-241 99q-99 99-99 241t99 241q99 99 241 99t241-99Zm-241.5-22q57.5 0 106-26t78.5-72.4q6-1" +
            "1.6-.75-22.6-6.75-11-20.25-11H316.92q-13.92 0-20.42 11-6.5 11-.5 22.6 30 46.4 78.5 72.4 48.5 26" +
            " 105 26Z"
        )
    }

    /** A solid play triangle with soft corners, for voice messages. Drawn for this app. */
    val Play: ImageVector by lazy {
        ImageVector.Builder("Wupp.VoicePlay", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = addPathNodes("M4 2.85L20 12L4 21.15z"),
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 3f,
                strokeLineJoin = StrokeJoin.Round
            )
        }.build()
    }

    /** [icon] grown by [by] on every side, in its own 24 unit grid. Drawn behind it, it cuts it free of a picture. */
    fun grown(icon: ImageVector, by: Float): ImageVector =
        ImageVector.Builder(
            "${icon.name}.Grown", icon.defaultWidth, icon.defaultHeight, icon.viewportWidth, icon.viewportHeight
        ).apply {
            icon.root.filterIsInstance<VectorPath>().forEach { path ->
                addPath(
                    pathData = path.pathData,
                    fill = SolidColor(Color.Black),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = by * 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            }
        }.build()

    /** Material Symbols are drawn on a 960 grid whose y runs from -960 to 0. */
    private fun symbol(name: String, path: String, autoMirror: Boolean = false): ImageVector =
        ImageVector.Builder("$PREFIX$name", 24.dp, 24.dp, 960f, 960f, autoMirror = autoMirror).apply {
            addGroup(translationY = 960f)
            addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            clearGroup()
        }.build()
}
