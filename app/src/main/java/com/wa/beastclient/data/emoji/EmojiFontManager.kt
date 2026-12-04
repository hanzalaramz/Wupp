package com.wa.beastclient.data.emoji

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.annotation.StringRes
import com.wa.beastclient.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Emoji looks people can pick (#497). Only openly licensed fonts, fetched on demand from a
 * pinned release and checked against a SHA-256, so nothing is bundled in the APK. Apple and
 * WhatsApp emoji art is copyrighted, so it's never offered; people can import a font they own.
 */
enum class EmojiStyle(
    val key: String,
    @StringRes val labelRes: Int,
    val url: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    /** License line shown in the picker; required for CC BY-SA. */
    @StringRes val creditRes: Int = 0
) {
    SYSTEM("system", R.string.emoji_style_system),
    NOTO(
        key = "noto",
        labelRes = R.string.emoji_style_noto,
        url = "https://cdn.jsdelivr.net/gh/googlefonts/noto-emoji@v2.047/fonts/NotoColorEmoji.ttf",
        sha256 = "39ee3c587e10e89669b9ff32703261d10d5f9c4dd5ad147b6b5a1c5200591817",
        sizeBytes = 10_643_852L,
        creditRes = R.string.emoji_style_noto_credit
    ),
    OPENMOJI(
        key = "openmoji",
        labelRes = R.string.emoji_style_openmoji,
        url = "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@17.0.0/font/OpenMoji-color-cbdt/OpenMoji-color-cbdt.ttf",
        sha256 = "a541ac344a05bf1aa12585790c86bb2a40649940866d317d492f944bbf139795",
        sizeBytes = 6_696_312L,
        creditRes = R.string.emoji_style_openmoji_credit
    ),
    CUSTOM("custom", R.string.emoji_style_custom);

    val isDownloadable: Boolean get() = url.isNotBlank()

    companion object {
        fun fromKey(key: String): EmojiStyle = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

object EmojiFontManager {
    private val _fontVersion = MutableStateFlow(0)
    /** Goes up whenever a font file is added, replaced or removed, so screens reload it. */
    val fontVersion: StateFlow<Int> = _fontVersion.asStateFlow()

    /** Imported fonts bigger than this are refused; real emoji fonts are 5–25 MB. */
    private const val MAX_CUSTOM_FONT_BYTES = 40L * 1024 * 1024
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private fun dir(context: Context): File = File(context.filesDir, "emoji_fonts").apply { mkdirs() }

    fun fileFor(context: Context, style: EmojiStyle): File? = when (style) {
        EmojiStyle.SYSTEM -> null
        // Each import gets its own name, so a replaced font is never served from a cache.
        EmojiStyle.CUSTOM -> customFiles(context).maxByOrNull { it.lastModified() }
        else -> File(dir(context), "${style.key}.ttf")
    }

    private fun customFiles(context: Context): List<File> =
        dir(context).listFiles { f -> f.name.startsWith("custom-") && f.name.endsWith(".ttf") }?.toList().orEmpty()

    fun isReady(context: Context, style: EmojiStyle): Boolean =
        style == EmojiStyle.SYSTEM || fileFor(context, style)?.let { it.isFile && it.length() > 0L } == true

    /** The font file to draw emoji with, or null for the phone's own emoji. */
    fun activeFontPath(context: Context, styleKey: String): String? {
        val style = EmojiStyle.fromKey(styleKey)
        if (style == EmojiStyle.SYSTEM || !isReady(context, style)) return null
        return fileFor(context, style)?.absolutePath
    }

    /**
     * Downloads [style]'s font, reporting progress from 0 to 1. The file only replaces the
     * old one after its SHA-256 matches, so a broken or tampered download is never used.
     * This talks to the font's CDN only, never to WhatsApp.
     */
    suspend fun download(context: Context, style: EmojiStyle, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(style.isDownloadable) { "not downloadable" }
                val target = fileFor(context, style) ?: error("no file")
                val temp = File(target.parentFile, "${target.name}.part")
                val conn = (URL(style.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                }
                try {
                    check(conn.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conn.responseCode}" }
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: style.sizeBytes
                    val digest = MessageDigest.getInstance("SHA-256")
                    conn.inputStream.use { input ->
                        temp.outputStream().use { output ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                done += read
                                if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    check(hash == style.sha256) { "checksum mismatch" }
                    if (target.exists()) target.delete()
                    check(temp.renameTo(target)) { "could not save font" }
                    _fontVersion.update { it + 1 }
                    target
                } finally {
                    conn.disconnect()
                    if (temp.exists()) temp.delete()
                }
            }
        }

    /** Copies a font the user picked into Wupp, after checking Android can load it. */
    suspend fun importCustom(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(dir(context), "custom-${System.currentTimeMillis()}.ttf")
            val temp = File(target.parentFile, "custom.import")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            total += read
                            check(total <= MAX_CUSTOM_FONT_BYTES) { "font too large" }
                            output.write(buf, 0, read)
                        }
                    }
                } ?: error("can't read file")
                check(temp.length() > 0L) { "empty file" }
                check(hasFontHeader(temp)) { "not a font" }
                // Android must be able to open it as a font, or we don't keep it.
                checkNotNull(Typeface.Builder(temp).build()) { "not a font" }
                check(temp.renameTo(target)) { "could not save font" }
                customFiles(context).filter { it != target }.forEach { it.delete() }
                _fontVersion.update { it + 1 }
                target
            } finally {
                if (temp.exists()) temp.delete()
            }
        }
    }

    /** TrueType, OpenType or collection signature in the first four bytes. */
    internal fun hasFontHeader(file: File): Boolean {
        val head = ByteArray(4)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 4) return false
        return isFontSignature(head)
    }

    internal fun isFontSignature(head: ByteArray): Boolean {
        if (head.size < 4) return false
        val tag = String(head, 0, 4, Charsets.ISO_8859_1)
        return tag == "OTTO" || tag == "true" || tag == "ttcf" ||
            (head[0] == 0.toByte() && head[1] == 1.toByte() && head[2] == 0.toByte() && head[3] == 0.toByte())
    }

    /** Frees the space of a downloaded or imported font. */
    fun delete(context: Context, style: EmojiStyle) {
        if (fileFor(context, style)?.takeIf { it.exists() }?.delete() == true) _fontVersion.update { it + 1 }
    }
}
