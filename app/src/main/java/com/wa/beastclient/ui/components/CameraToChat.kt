package com.wa.beastclient.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.security.AppLockManager
import java.io.File

/**
 * Take a photo first, pick the chat after, like the official app's camera button and launcher
 * shortcut (#297, #384). Returns a function that asks for the camera permission if needed,
 * opens the camera, and hands the saved photo to [onCaptured].
 */
@Composable
fun rememberCameraToChatLauncher(onCaptured: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latestOnCaptured by rememberUpdatedState(onCaptured)
    // Saved across activity recreation: the camera app may push Wupp out of memory.
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingUri?.let(Uri::parse)
        pendingUri = null
        if (saved && uri != null) latestOnCaptured(uri)
    }

    val launchCamera: () -> Unit = remember(context) {
        {
            runCatching {
                val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
                val photo = File(dir, "wupp_cam_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
                pendingUri = uri.toString()
                AppLockManager.suspendNextBackgroundLock()
                takePicture.launch(uri)
            }.onFailure {
                pendingUri = null
                Toast.makeText(context, appString(R.string.chat_unable_to_open_camera_on_this), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, appString(R.string.chat_camera_permission_required_to_take_photos), Toast.LENGTH_SHORT).show()
        }
    }

    return remember(context) {
        {
            val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (hasCamera) launchCamera() else permission.launch(Manifest.permission.CAMERA)
        }
    }
}
