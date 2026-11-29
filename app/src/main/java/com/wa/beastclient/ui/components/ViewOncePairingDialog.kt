package com.wa.beastclient.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.wa.beastclient.domain.stealth.ViewOncePairingProfile
import com.wa.beastclient.ui.theme.LocalWaColors
import java.io.File
import java.io.FileOutputStream

/**
 * Mobile View-Once pairing profiles require QR code registration because WhatsApp rejects
 * non-browser companion platform IDs during phone-number pair-code handshakes.
 */
internal fun isQrOnlyPairingRequired(profile: ViewOncePairingProfile): Boolean =
    profile.isViewOnceCompatible

internal fun shouldShowViewOnceFallbackBanner(
    profile: ViewOncePairingProfile,
    strippedWarning: Boolean
): Boolean = profile.isViewOnceCompatible && strippedWarning

internal fun resolveQrRemainingSeconds(
    receivedAtMs: Long,
    timeoutSecs: Int,
    nowMs: Long
): Int {
    if (receivedAtMs <= 0L || timeoutSecs <= 0) return 0
    val elapsedSecs = ((nowMs - receivedAtMs).coerceAtLeast(0L) / 1000L).toInt()
    return (timeoutSecs - elapsedSecs).coerceAtLeast(0)
}

/**
 * Renders the QR bitmap onto a crisp padded white PNG card in `cacheDir` and opens Android's
 * share sheet so single-phone users can display the QR on another screen for scanning.
 */
internal fun sharePairingQrImage(
    context: Context,
    qrBitmap: Bitmap,
    profileLabel: String
): Boolean {
    return runCatching {
        val pad = 48
        val cardW = qrBitmap.width + (pad * 2)
        val cardH = qrBitmap.height + (pad * 2)
        val card = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        canvas.drawColor(AndroidColor.WHITE)
        canvas.drawBitmap(qrBitmap, pad.toFloat(), pad.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))

        val outFile = File(context.cacheDir, "wupp_link_qr.png")
        FileOutputStream(outFile).use { fos ->
            card.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        card.recycle()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Wupp Link QR ($profileLabel)")
            putExtra(Intent.EXTRA_TEXT, "Scan this QR code in WhatsApp > Linked Devices to link Wupp ($profileLabel).")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Wupp QR to another screen").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.onFailure {
        Toast.makeText(context, "Unable to share QR code image", Toast.LENGTH_SHORT).show()
    }.getOrDefault(false)
}

@Composable
fun ViewOncePairingDialog(
    currentProfile: ViewOncePairingProfile,
    isLoggedIn: Boolean,
    isSwitching: Boolean,
    onApplyProfile: (ViewOncePairingProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    var enabled by remember(currentProfile) { mutableStateOf(currentProfile.isViewOnceCompatible) }
    var selectedMobileProfile by remember(currentProfile) {
        mutableStateOf(
            if (currentProfile.isViewOnceCompatible) currentProfile
            else ViewOncePairingProfile.ANDROID_COMPANION
        )
    }

    val targetProfile = if (enabled) selectedMobileProfile else ViewOncePairingProfile.STANDARD
    val hasChanged = targetProfile != currentProfile

    AlertDialog(
        onDismissRequest = { if (!isSwitching) onDismiss() },
        containerColor = colors.elevatedBar,
        shape = RoundedCornerShape(26.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.accentGreen.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = null,
                    tint = colors.accentGreen,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = "View Once Mode (QR Only)",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Master opt-in switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.appSurface)
                        .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                        .clickable(enabled = !isSwitching) { enabled = !enabled }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable View Once Delivery",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (enabled) "Registers as mobile companion via QR" else "Standard WhatsApp Web companion",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = enabled,
                        enabled = !isSwitching,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.accentGreen
                        )
                    )
                }

                if (enabled) {
                    Text(
                        text = "Choose Pairing Profile",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                    )

                    ViewOncePairingProfile.VIEW_ONCE_PROFILES.forEach { profile ->
                        val selected = selectedMobileProfile == profile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) colors.accentGreen.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                                    else colors.appSurface
                                )
                                .border(
                                    width = if (selected) 1.2.dp else 0.8.dp,
                                    color = if (selected) colors.accentGreen.copy(alpha = 0.65f) else colors.divider,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable(enabled = !isSwitching) { selectedMobileProfile = profile }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) colors.accentGreen else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.title,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = profile.subtitle,
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp
                                )
                            }
                        }
                    }
                }

                // Clear QR + zero-loss explanation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.brightGreen.copy(alpha = 0.10f))
                        .border(0.8.dp, colors.brightGreen.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .padding(11.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = colors.brightGreen,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isLoggedIn) {
                            "Switching cleanly unlinks only your current session so there is zero key residue. All local chats, saved media, and settings stay safe. You will scan a fresh QR code next."
                        } else {
                            "View Once mode uses QR code linking only. Phone number pairing is disabled while this mode is active."
                        },
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }

                // Honest risk heads-up
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFFB300).copy(alpha = if (colors.isDark) 0.12f else 0.10f))
                        .border(0.8.dp, Color(0xFFFFB300).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(11.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFFFB300),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mobile companion profiles carry higher WhatsApp session-logout and flag risk than Standard Mode. You can switch back to Standard anytime.",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hasChanged) {
                        onApplyProfile(targetProfile)
                    }
                    onDismiss()
                },
                enabled = !isSwitching,
                shape = RoundedCornerShape(100),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentGreen,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = when {
                        !hasChanged -> "Done"
                        enabled && isLoggedIn -> "Reset & Relink with QR"
                        enabled -> "Use QR Profile"
                        isLoggedIn -> "Switch to Standard"
                        else -> "Use Standard"
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSwitching
            ) {
                Text(
                    text = "Cancel",
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    )
}
