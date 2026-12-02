package com.wa.beastclient.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/**
 * Types the composer tells the keyboard it accepts. Some keyboards only light up their GIF and
 * sticker buttons when they see the exact type, not just `image/` with a wildcard (#300).
 */
internal val KEYBOARD_IMAGE_MIME_TYPES = arrayOf(
    "video/mp4", "image/gif", "image/webp", "image/png", "image/jpeg", "image/*"
)

/**
 * Picks the best type a keyboard offered: an MP4 GIF first (it can be sent as a real GIF), then
 * a GIF, a sticker, then any other image. Null if it offered nothing usable.
 */
internal fun pickKeyboardImageMime(offered: List<String?>): String? {
    val types = offered.filterNotNull()
    return types.firstOrNull { it.equals("video/mp4", ignoreCase = true) }
        ?: types.firstOrNull { it.equals("image/gif", ignoreCase = true) }
        ?: types.firstOrNull { it.equals("image/webp", ignoreCase = true) }
        ?: types.firstOrNull { it.startsWith("image/", ignoreCase = true) }
}

/**
 * Lets the keyboard insert images into the text field inside [content].
 *
 * Text fields built on `TextFieldValue` don't advertise image support to the keyboard, so
 * Gboard and others show "this app doesn't support image insertion" when you paste a copied
 * image. This wraps the field's input connection to accept `image/` content and hands it to
 * [onImage]. The caller must call `release` once it has finished reading the [Uri].
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KeyboardImageReceiver(
    enabled: Boolean = true,
    onImage: (uri: Uri, mimeType: String, release: () -> Unit) -> Unit,
    content: @Composable () -> Unit
) {
    val currentOnImage by rememberUpdatedState(onImage)
    val currentEnabled by rememberUpdatedState(enabled)
    val interceptor = remember {
        object : PlatformTextInputInterceptor {
            override suspend fun interceptStartInputMethod(
                request: PlatformTextInputMethodRequest,
                nextHandler: PlatformTextInputSession
            ): Nothing {
                nextHandler.startInputMethod(object : PlatformTextInputMethodRequest {
                    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                        val base = request.createInputConnection(outAttributes)
                        if (!currentEnabled) return base
                        EditorInfoCompat.setContentMimeTypes(outAttributes, KEYBOARD_IMAGE_MIME_TYPES)
                        return InputConnectionCompat.createWrapper(base, outAttributes) { info, flags, _ ->
                            val description = info.description
                            val mime = pickKeyboardImageMime(
                                (0 until description.mimeTypeCount).map { description.getMimeType(it) }
                            ) ?: return@createWrapper false
                            val needsGrant = flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0
                            if (needsGrant && runCatching { info.requestPermission() }.isFailure) {
                                return@createWrapper false
                            }
                            currentOnImage(info.contentUri, mime) {
                                if (needsGrant) runCatching { info.releasePermission() }
                            }
                            true
                        }
                    }
                })
            }
        }
    }
    InterceptPlatformTextInput(interceptor = interceptor, content = content)
}

/** The first image uri on the clipboard with its mime type, or null if there is none. */
internal fun clipboardImage(context: Context): Pair<Uri, String>? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    return runCatching {
        val clip = cm.primaryClip ?: return null
        val mime = clip.description?.filterMimeTypes("image/*")?.firstOrNull() ?: return null
        for (i in 0 until clip.itemCount) {
            val uri = clip.getItemAt(i).uri
            if (uri != null) return uri to mime
        }
        null
    }.getOrNull()
}
