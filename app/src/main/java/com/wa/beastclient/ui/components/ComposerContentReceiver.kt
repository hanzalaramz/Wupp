package com.wa.beastclient.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/** Mime types the composer accepts from the keyboard (pasted images, GIFs, stickers). */
val ComposerAcceptedMimeTypes: Array<String> = arrayOf("image/*")

/**
 * Lets the keyboard paste or insert images and GIFs into the text field inside [content].
 *
 * The keyboard only offers image paste when the text field says it can take images. The
 * Compose text field does not say that by default, so the keyboard shows an
 * "app does not support images" message. This adds the missing declaration and hands any
 * inserted image to [onContent]. Plain text input is untouched.
 *
 * [onContent] gets the content uri, its mime type and a `release` callback. Call `release`
 * once the file is copied, because the uri can stop working after that. Return true if you
 * will handle the content; on false the permission is released here.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ComposerContentReceiver(
    onContent: (uri: Uri, mimeType: String, release: () -> Unit) -> Boolean,
    content: @Composable () -> Unit
) {
    val latest by rememberUpdatedState(onContent)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(
                object : PlatformTextInputMethodRequest {
                    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                        val base = request.createInputConnection(outAttributes)
                        EditorInfoCompat.setContentMimeTypes(outAttributes, ComposerAcceptedMimeTypes)
                        return InputConnectionCompat.createWrapper(base, outAttributes) { info, flags, _ ->
                            val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 &&
                                (flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0
                            if (needsPermission && runCatching { info.requestPermission() }.isFailure) {
                                return@createWrapper false
                            }
                            val release = { runCatching { info.releasePermission() }; Unit }
                            val mime = info.description.getMimeType(0)
                            val handled = mime != null && latest(info.contentUri, mime, release)
                            if (!handled) release()
                            handled
                        }
                    }
                }
            )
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

/**
 * Wraps the normal text toolbar so "Paste" also works when the clipboard holds an image.
 * Text paste keeps going through the original toolbar.
 */
private class ImagePasteTextToolbar(
    private val original: TextToolbar,
    private val hasImage: () -> Boolean,
    private val pasteImage: () -> Unit
) : TextToolbar {
    override val status: TextToolbarStatus get() = original.status

    override fun hide() = original.hide()

    private fun wrapPaste(paste: (() -> Unit)?): (() -> Unit)? {
        if (paste == null && !hasImage()) return null
        return {
            if (hasImage()) pasteImage() else paste?.invoke()
        }
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        original.showMenu(rect, onCopyRequested, wrapPaste(onPasteRequested), onCutRequested, onSelectAllRequested)
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
        onAutofillRequested: (() -> Unit)?
    ) {
        original.showMenu(
            rect, onCopyRequested, wrapPaste(onPasteRequested), onCutRequested,
            onSelectAllRequested, onAutofillRequested
        )
    }
}

/** A text toolbar that pastes clipboard images through [onImage] and everything else as usual. */
@Composable
fun rememberImagePasteToolbar(
    onImage: (uri: Uri, mimeType: String, release: () -> Unit) -> Boolean
): TextToolbar {
    val context = LocalContext.current
    val original = LocalTextToolbar.current
    val latest by rememberUpdatedState(onImage)
    return remember(original, context) {
        ImagePasteTextToolbar(
            original = original,
            hasImage = { clipboardImage(context) != null },
            pasteImage = {
                clipboardImage(context)?.let { (uri, mime) -> latest(uri, mime) {} }
            }
        )
    }
}
