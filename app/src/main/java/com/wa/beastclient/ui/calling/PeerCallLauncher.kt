package com.wa.beastclient.ui.calling

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.CallStateManager
import com.wa.beastclient.core.calling.extractDialablePhoneDigits
import com.wa.beastclient.core.calling.isMetaAiCallBlocked
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.components.ColdCallDialog
import com.wa.beastclient.ui.components.GhostGuardDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Who to call, and how. */
internal data class PeerCallRequest(
    val peerJid: String,
    val peerName: String,
    val avatarPath: String?,
    val isVideo: Boolean
) {
    val isGroup: Boolean get() = peerJid.endsWith("@g.us")
}

/** The phone number behind [jid], or "" when Wupp doesn't know it (a hidden number). */
internal suspend fun resolveCallPhoneDigits(jid: String): String = withContext(Dispatchers.IO) {
    extractDialablePhoneDigits(jid).ifEmpty {
        val entry = runCatching {
            JSONObject(WaRealtimeService.resolveParticipantNamesJson(jid)).optJSONObject(jid)
        }.getOrNull()
        extractDialablePhoneDigits(jid, entry?.optString("altJid").orEmpty(), entry?.optString("phone").orEmpty())
    }
}

/** Permissions Wupp still has to ask for before a voice or video call. */
internal fun missingCallPermissions(context: Context, isVideo: Boolean): List<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (isVideo) add(Manifest.permission.CAMERA)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
}.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

/**
 * Starts calls from a screen that isn't the chat, with the same checks the chat makes: offline
 * mode, calling turned off, permissions, Ghost Mode and numbers you never talked to.
 *
 * Call this once in the screen; it also shows the dialogs those checks need.
 *
 * @param isKnownPeer false when a call would be the first contact with an unsaved number.
 * @param onStopGhostPrompt the user ticked "don't show again" on the Ghost Mode question.
 */
@Composable
internal fun rememberPeerCallLauncher(
    ownJid: String,
    isKnownPeer: suspend (String) -> Boolean,
    onStopGhostPrompt: () -> Unit
): (PeerCallRequest) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stealth by StealthMatrixManager.config.collectAsStateWithLifecycle()

    var awaitingPermission by remember { mutableStateOf<PeerCallRequest?>(null) }
    var awaitingGhostAnswer by remember { mutableStateOf<PeerCallRequest?>(null) }
    var awaitingColdCallAnswer by remember { mutableStateOf<PeerCallRequest?>(null) }
    var dontAskGhostAgain by remember { mutableStateOf(false) }
    // The number to open in official WhatsApp when calling is off in Wupp; null hides the dialog.
    var setupForDigits by remember { mutableStateOf<String?>(null) }

    fun toast(id: Int) = Toast.makeText(context, appString(id), Toast.LENGTH_SHORT).show()

    fun place(request: PeerCallRequest) {
        scope.launch {
            val digits = if (request.isGroup) "" else resolveCallPhoneDigits(request.peerJid)
            if (!request.isGroup && digits.isEmpty()) {
                toast(R.string.chat_unable_to_resolve_contact_phone_number)
                return@launch
            }
            CallStateManager.startOutgoingCall(
                context = context,
                peerJid = request.peerJid,
                peerName = request.peerName,
                peerAvatarPath = request.avatarPath,
                phoneDigits = digits,
                isVideo = request.isVideo,
                isGroup = request.isGroup
            )
        }
    }

    fun checkPeerThenPlace(request: PeerCallRequest) {
        scope.launch {
            if (request.isGroup || isKnownPeer(request.peerJid)) place(request) else awaitingColdCallAnswer = request
        }
    }

    fun checkGhostThenPlace(request: PeerCallRequest) {
        if (stealth.ghostPresence && stealth.ghostOutboundGuardPrompt) {
            awaitingGhostAnswer = request
        } else {
            checkPeerThenPlace(request)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val request = awaitingPermission ?: return@rememberLauncherForActivityResult
        awaitingPermission = null
        // Bluetooth is only for headsets, so a call goes ahead without it.
        val blocked = missingCallPermissions(context, request.isVideo) - Manifest.permission.BLUETOOTH_CONNECT
        when {
            blocked.isEmpty() -> checkGhostThenPlace(request)
            request.isVideo -> toast(R.string.chat_microphone_amp_camera_permissions_are_required)
            else -> toast(R.string.chat_microphone_permission_is_required_for_voice)
        }
    }

    awaitingGhostAnswer?.let { request ->
        GhostGuardDialog(
            dontAskAgain = dontAskGhostAgain,
            onDontAskAgainChange = { dontAskGhostAgain = it },
            onConfirm = {
                awaitingGhostAnswer = null
                if (dontAskGhostAgain) {
                    dontAskGhostAgain = false
                    onStopGhostPrompt()
                    Toast.makeText(context, appString(R.string.ghost_guard_turned_off_hint), Toast.LENGTH_LONG).show()
                }
                checkPeerThenPlace(request)
            },
            onDismiss = { awaitingGhostAnswer = null }
        )
    }
    awaitingColdCallAnswer?.let { request ->
        ColdCallDialog(
            onConfirm = {
                awaitingColdCallAnswer = null
                place(request)
            },
            onDismiss = { awaitingColdCallAnswer = null }
        )
    }
    setupForDigits?.let { digits ->
        CallingSetupDialog(
            ownJid = ownJid,
            stealth = stealth,
            onDismiss = { setupForDigits = null },
            onCallViaOfficialApp = {
                setupForDigits = null
                CallStateManager.openOfficialWhatsApp(context, digits)
            }
        )
    }

    return { request ->
        when {
            isMetaAiCallBlocked(request.peerJid) -> toast(R.string.chat_this_chat_doesn_t_support_whatsapp)
            stealth.offlineMode -> toast(R.string.chat_disable_offline_mode_to_place_calls)
            stealth.callBackendMode == CallBackendMode.OFF -> scope.launch {
                setupForDigits = if (request.isGroup) "" else resolveCallPhoneDigits(request.peerJid)
            }
            else -> {
                val missing = missingCallPermissions(context, request.isVideo)
                if (missing.isEmpty()) {
                    checkGhostThenPlace(request)
                } else {
                    awaitingPermission = request
                    permissionLauncher.launch(missing.toTypedArray())
                }
            }
        }
    }
}
