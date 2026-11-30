package com.wa.beastclient.ui.components

import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.interceptPlatformTextInput
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/** Mime types the composer accepts from the keyboard (pasted images, GIFs, stickers). */
val ComposerAcceptedMimeTypes: Array<String> = arrayOf("image/*")

/**
 * Lets the keyboard paste or insert images and GIFs into the composer.
 *
 * The keyboard only offers image paste when the text field says it can take images. The
 * Compose text field does not say that by default, so the keyboard shows an
 * "app does not support images" message. This modifier adds the missing declaration and
 * hands any inserted image to [onContent]. Plain text input is untouched.
 *
 * [onContent] gets the content uri, its mime type and a `release` callback. Call `release`
 * once the file is copied, because the uri can stop working after that.
 * Return true if you will handle the content.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.composerContentReceiver(
    onContent: (uri: Uri, mimeType: String, release: () -> Unit) -> Boolean
): Modifier = interceptPlatformTextInput { request, session ->
    session.startInputMethod(
        object : PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                val base = request.createInputConnection(outAttributes)
                EditorInfoCompat.setContentMimeTypes(outAttributes, ComposerAcceptedMimeTypes)
                return InputConnectionCompat.createWrapper(base, outAttributes) { info, flags, _ ->
                    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 &&
                        (flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0
                    if (needsPermission) {
                        val granted = runCatching { info.requestPermission() }.getOrDefault(false)
                        if (!granted) return@createWrapper false
                    }
                    val mime = info.description.getMimeType(0)
                    onContent(info.contentUri, mime) {
                        runCatching { info.releasePermission() }
                    }
                }
            }
        }
    )
}
