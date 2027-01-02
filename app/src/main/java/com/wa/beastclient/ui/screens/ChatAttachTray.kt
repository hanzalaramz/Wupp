package com.wa.beastclient.ui.screens

import android.content.Context
import android.location.Location
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.video.Quality
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.BuiltinSticker
import com.wa.beastclient.data.media.CustomStickerItem
import com.wa.beastclient.data.media.OutboundQualityMode
import com.wa.beastclient.domain.security.AppLockManager
import com.wa.beastclient.ui.components.ChatEmojiPickerDock
import com.wa.beastclient.ui.components.deleteBeforeSelection
import com.wa.beastclient.ui.components.insertTextAtSelection
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.icons.WuppGlyphs
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.AttachTint
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import java.io.File
import kotlinx.coroutines.launch

/** What (+) opens: quick tools on top, then photos, camera, documents and the rest. */
@Composable
internal fun ColumnScope.ChatAttachTray(c: OpenChat, actions: ChatActions) {
    val reducedMotion by c.reducedMotion
    AnimatedVisibility(
        visible = c.ui.showAttachTray && !c.isRecording.value,
        enter = WuppMotion.riseFromBottomEnter(WuppMotion.LONG_MS, reducedMotion),
        exit = WuppMotion.sinkToBottomExit(WuppMotion.LONG_MS, reducedMotion)
    ) {
        AttachTray(c, actions)
    }
}

/** The tray's own colors. */
@Immutable
private class TrayColors(val sheet: Color, val tile: Color, val border: Color, val label: Color)

@Composable
private fun trayColors(): TrayColors {
    val colors = LocalWaColors.current
    return remember(colors) {
        if (colors.isDark) {
            TrayColors(
                sheet = WuppChatColors.AttachTrayDark,
                tile = WuppChatColors.AttachTileDark,
                border = WuppChatColors.AttachTileLineDark,
                label = WuppChatColors.AttachNameDark
            )
        } else {
            TrayColors(
                sheet = colors.appSurface,
                tile = WuppChatColors.AttachTileLight,
                border = WuppChatColors.AttachTileLineLight,
                label = colors.textSecondary
            )
        }
    }
}

@Composable
private fun AttachTray(c: OpenChat, actions: ChatActions) {
    val tray = trayColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tray.sheet)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        QuickTools(c, actions, tray)
        AttachTiles(c, actions, tray)
    }
}

/** Top row: three quick tools, a round button with its name underneath. */
@Composable
private fun QuickTools(c: OpenChat, actions: ChatActions, tray: TrayColors) {
    val ui = c.ui
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        ComposerQuickPill(
            icon = Icons.Rounded.Schedule,
            iconTint = AttachTint.Schedule,
            label = appString(R.string.chat_schedule_nmessage),
            pillBg = tray.tile,
            pillBorder = tray.border,
            labelColor = tray.label,
            modifier = Modifier.weight(1f),
            onClick = {
                ui.showAttachTray = false
                ui.editingScheduledMessage = null
                ui.showScheduleDialog = true
            }
        )
        val quality = ui.qualityMode
        val qualityTint = if (quality == OutboundQualityMode.STANDARD) AttachTint.Idle else AttachTint.Quality
        ComposerQuickPill(
            icon = Icons.Rounded.HighQuality,
            iconTint = qualityTint,
            label = when (quality) {
                OutboundQualityMode.HD -> appString(R.string.chat_hd_quality)
                OutboundQualityMode.ORIGINAL -> appString(R.string.chat_quality_original_short)
                OutboundQualityMode.STANDARD -> appString(R.string.chat_quality_standard_short)
                else -> quality.label
            },
            pillBg = tray.tile,
            pillBorder = if (quality != OutboundQualityMode.STANDARD) qualityTint.copy(alpha = 0.45f) else tray.border,
            labelColor = tray.label,
            modifier = Modifier.weight(1f),
            onClick = {
                ui.qualityMode = when (ui.qualityMode) {
                    OutboundQualityMode.HD -> OutboundQualityMode.ORIGINAL
                    OutboundQualityMode.ORIGINAL -> OutboundQualityMode.STANDARD
                    else -> OutboundQualityMode.HD
                }
                actions.toast(appString(R.string.chat_media_quality, ui.qualityMode.label))
            }
        )
        // In a group a silent @everyone, elsewhere what's waiting to be sent.
        if (c.isGroup.value) {
            ComposerQuickPill(
                icon = Icons.Rounded.AlternateEmail,
                iconTint = if (ui.ghostMentionEveryone) colors.accentGreen else AttachTint.Idle,
                label = appString(R.string.chat_silent_everyone),
                pillBg = tray.tile,
                pillBorder = if (ui.ghostMentionEveryone) colors.accentGreen.copy(alpha = 0.50f) else tray.border,
                labelColor = tray.label,
                modifier = Modifier.weight(1f),
                onClick = { ui.ghostMentionEveryone = !ui.ghostMentionEveryone }
            )
        } else {
            ComposerQuickPill(
                icon = Icons.Rounded.EventNote,
                iconTint = AttachTint.Scheduled,
                label = appString(R.string.chat_scheduled_nqueue),
                pillBg = tray.tile,
                pillBorder = tray.border,
                labelColor = tray.label,
                modifier = Modifier.weight(1f),
                onClick = {
                    ui.showAttachTray = false
                    ui.showScheduledSheet = true
                }
            )
        }
    }
}

/**
 * Four per row, each with its own color. Stickers open from the emoji button; this chat's wallpaper
 * and privacy live in the chat menu (and the chat list's long-press), like WhatsApp.
 */
@Composable
private fun AttachTiles(c: OpenChat, actions: ChatActions, tray: TrayColors) {
    val privacyShortcut by c.settings.part { privacyInAttachMenu }
    val tiles = remember(c, actions, privacyShortcut) { attachTiles(c.ui, actions, privacyShortcut) }
    tiles.chunked(ATTACH_TILES_PER_ROW).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth()) {
            row.forEach { item ->
                ComposerAttachTile(
                    icon = item.icon,
                    iconTint = item.tint,
                    label = appString(item.label),
                    tileBg = tray.tile,
                    tileBorder = tray.border,
                    labelColor = tray.label,
                    modifier = Modifier.weight(1f),
                    onLongClick = item.onLongClick,
                    onClick = item.onClick
                )
            }
            repeat(ATTACH_TILES_PER_ROW - row.size) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun attachTiles(ui: ChatScreenState, actions: ChatActions, privacyShortcut: Boolean) = buildList {
    fun tile(icon: ImageVector, @StringRes label: Int, tint: Color, open: () -> Unit) =
        add(ComposerAttachItem(icon, label, tint) { ui.showAttachTray = false; open() })

    /** Opens another app's screen. Coming back from it doesn't ask for the app lock. */
    fun picker(icon: ImageVector, @StringRes label: Int, tint: Color, open: () -> Unit) =
        tile(icon, label, tint) { AppLockManager.suspendNextBackgroundLock(); open() }

    picker(WuppGlyphs.AttachGallery, R.string.chat_gallery, AttachTint.Gallery) {
        actions.launchers.photosAndVideos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }
    add(
        ComposerAttachItem(
            WuppGlyphs.AttachCamera,
            R.string.chat_camera,
            AttachTint.Camera,
            onLongClick = { actions.openCamera(video = true) }
        ) { actions.openCamera() }
    )
    picker(WuppGlyphs.AttachDocument, R.string.contact_info_document, AttachTint.Document) {
        actions.launchers.anyFile.launch("*/*")
    }
    tile(WuppGlyphs.AttachLocation, R.string.chat_location, AttachTint.Location) { ui.showShareLocationSheet = true }
    tile(WuppGlyphs.AttachContact, R.string.chat_attach_contact, AttachTint.Contact) { ui.showInAppContactPicker = true }
    tile(WuppGlyphs.AttachPoll, R.string.poll_label, AttachTint.Poll) { ui.showCreatePollDialog = true }
    picker(WuppGlyphs.AttachAudio, R.string.ui_contact_info_audio, AttachTint.Audio) {
        actions.launchers.audio.launch("audio/*")
    }
    // Optional shortcut to this chat's privacy controls (#768), off by default.
    if (privacyShortcut) {
        tile(WuppGlyphs.AttachPrivacy, R.string.chat_privacy, AttachTint.Privacy) { ui.showGhostOverrideSheet = true }
    }
}

/** Emoji, GIFs and stickers, as tall as the keyboard; pull it up for more, like WhatsApp. */
@Composable
internal fun ChatEmojiPanel(c: OpenChat, actions: ChatActions) {
    val ui = c.ui
    val viewModel = c.viewModel
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("wupp_ui_prefs", Context.MODE_PRIVATE) }
    val keyboardHeight by rememberKeyboardHeight(c.keyboard, prefs)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val height = if (ui.isDockExpanded) {
        (screenHeight * 0.72f).coerceIn(460.dp, 640.dp)
    } else {
        // At most about half the screen, for a phone held sideways.
        minOf(keyboardHeight, screenHeight * 0.48f)
    }
    // Collected from the start, so the panel opens with its stickers already there. They are only
    // read inside it.
    val stickers = ChatStickers(
        recent = viewModel.recentStickers.collectAsStateWithLifecycle(),
        favorites = viewModel.favoriteStickers.collectAsStateWithLifecycle(),
        favoriteKeys = viewModel.favoriteStickerKeys.collectAsStateWithLifecycle(),
        builtIn = viewModel.cuppyStickers.collectAsStateWithLifecycle(),
        custom = viewModel.customStickers.collectAsStateWithLifecycle()
    )
    EmojiDockSpace(ui = ui, keyboard = c.keyboard, desiredHeight = height) {
        EmojiPanel(c, actions, stickers, height)
    }
}

@Immutable
private data class ChatStickers(
    val recent: State<List<ChatMessage>>,
    val favorites: State<List<ChatMessage>>,
    val favoriteKeys: State<Set<String>>,
    val builtIn: State<List<BuiltinSticker>>,
    val custom: State<List<CustomStickerItem>>
)

@Composable
private fun EmojiPanel(c: OpenChat, actions: ChatActions, stickers: ChatStickers, height: Dp) {
    val ui = c.ui
    val viewModel = c.viewModel
    val recentGifs by viewModel.recentGifs.collectAsStateWithLifecycle()
    ChatEmojiPickerDock(
        dockHeight = height,
        colors = LocalWaColors.current,
        isExpanded = ui.isDockExpanded,
        onToggleExpand = { ui.isDockExpanded = !ui.isDockExpanded },
        onExpand = { ui.isDockExpanded = true },
        onCollapse = { ui.isDockExpanded = false },
        onDismiss = {
            ui.showEmojiPicker = false
            ui.isDockExpanded = false
        },
        onEmojiSelected = { emoji -> ui.draftValue = insertTextAtSelection(ui.draftValue, emoji) },
        onBackspace = { ui.draftValue = deleteBeforeSelection(ui.draftValue) },
        recentGifs = recentGifs,
        onGifSelected = { gif -> actions.sendGif(gif) },
        recentStickers = stickers.recent.value,
        favoriteStickers = stickers.favorites.value,
        favoriteStickerKeys = stickers.favoriteKeys.value,
        cuppyStickers = stickers.builtIn.value,
        customStickers = stickers.custom.value,
        onStickerSelected = { sticker -> actions.sendSavedSticker(sticker) },
        onSendBuiltinSticker = { sticker -> actions.sendSticker(sticker.file) },
        onSendCustomSticker = { sticker ->
            val file = File(sticker.filePath)
            if (file.exists() && file.length() > 0L) {
                actions.sendSticker(
                    file = file,
                    soundPath = sticker.soundPath,
                    soundMimeType = sticker.soundMimeType,
                    soundDurationSec = sticker.soundDurationSec
                )
            }
        },
        onDeleteCustomSticker = { sticker -> viewModel.deleteCustomSticker(sticker.id) },
        onToggleFavorite = { sticker -> viewModel.toggleFavoriteSticker(sticker) },
        onCreateSticker = { ui.showStickerStudioDialog = true },
        onStickerTabShown = { viewModel.fetchSyncedFavoriteStickers() }
    )
}

private const val ATTACH_TILES_PER_ROW = 4

private class ComposerAttachItem(
    val icon: ImageVector,
    @param:StringRes val label: Int,
    val tint: Color,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit
)

/** A quick tool in the attach tray: a wide round button with the icon, its name underneath. */
@Composable
private fun ComposerQuickPill(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val oneLine = label.replace('\n', ' ').trim()
    Column(
        modifier = modifier
            .clickable(
                interactionSource = interaction,
                // The ripple is on the button itself, not on its label.
                indication = null,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(72.dp)
                .height(38.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(0.8.dp, pillBorder, CircleShape)
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = oneLine,
            color = labelColor,
            fontSize = WuppTextSize.BodySmall,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ComposerAttachTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    tileBg: Color,
    tileBorder: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .combinedClickable(
                interactionSource = interaction,
                // The ripple is on the button itself, not on its label.
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(WuppRadius.XLarge))
                .background(tileBg)
                .border(0.5.dp, tileBorder.copy(alpha = 0.6f), RoundedCornerShape(WuppRadius.XLarge))
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = label,
            color = labelColor,
            fontSize = WuppTextSize.BodySmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
