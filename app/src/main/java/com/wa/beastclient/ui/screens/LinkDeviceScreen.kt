package com.wa.beastclient.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.wa.beastclient.R
import com.wa.beastclient.core.service.BridgeStatus
import com.wa.beastclient.domain.accounts.AccountManager
import com.wa.beastclient.domain.accounts.WuppAccount
import com.wa.beastclient.domain.stealth.ViewOncePairingProfile
import com.wa.beastclient.ui.components.AccountSwitcherSheet
import com.wa.beastclient.ui.components.isQrOnlyPairingRequired
import com.wa.beastclient.ui.components.resolveQrRemainingSeconds
import com.wa.beastclient.ui.components.sharePairingQrImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWaMonoFamily
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun LinkDeviceScreen(
    bridgeStatus: BridgeStatus,
    onPairPhone: (String, (String) -> Unit) -> Unit,
    onRefreshConnection: () -> Unit,
    accounts: List<WuppAccount> = emptyList(),
    activeAccountId: String = AccountManager.DEFAULT_ACCOUNT_ID,
    isSwitchingAccount: Boolean = false,
    onSwitchAccount: (String) -> Unit = {},
    onAddAccount: (String) -> Unit = {},
    onRenameAccount: (String, String) -> Unit = { _, _ -> },
    onRemoveAccount: (String) -> Unit = {},
    viewOncePairingProfile: ViewOncePairingProfile = ViewOncePairingProfile.STANDARD,
    isSwitchingPairingProfile: Boolean = false,
    onSelectViewOncePairingProfile: (ViewOncePairingProfile) -> Unit = {},
    onDismissViewOnceWarnings: () -> Unit = {}
) {
    val colors = LocalWaColors.current
    val mono = LocalWaMonoFamily.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }

    val isQrOnly = isQrOnlyPairingRequired(viewOncePairingProfile)

    // 0 = QR code, 1 = Phone number (locked to 0 when View Once mode is active)
    var selectedMode by rememberSaveable { mutableIntStateOf(0) }
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var requestedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var awaitingCode by remember { mutableStateOf(false) }
    var boostBrightness by remember { mutableStateOf(false) }

    LaunchedEffect(isQrOnly) {
        if (isQrOnly) {
            selectedMode = 0
            requestedCode = null
            awaitingCode = false
        }
    }

    // Temporarily boost screen brightness for easier QR scanning, always restoring on exit.
    DisposableEffect(boostBrightness) {
        val activity = context.findActivity()
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness
        if (boostBrightness && window != null) {
            val lp = window.attributes
            lp.screenBrightness = 1.0f
            window.attributes = lp
        }
        onDispose {
            if (boostBrightness && window != null && prevBrightness != null) {
                val lp = window.attributes
                lp.screenBrightness = prevBrightness
                window.attributes = lp
            }
        }
    }

    val activePairCode = if (isQrOnly) null else {
        requestedCode?.takeIf { it.isNotBlank() }
            ?: bridgeStatus.latestPairCode?.takeIf { it.isNotBlank() }
    }

    val qrAndroidBitmap = remember(bridgeStatus.latestQrCode) {
        bridgeStatus.latestQrCode?.takeIf { it.isNotBlank() }?.let { generateQrBitmap(it, 640) }
    }
    val qrBitmap = remember(qrAndroidBitmap) { qrAndroidBitmap?.asImageBitmap() }

    // Live 1-second countdown for the current QR rotation window.
    var qrRemainingSecs by remember(bridgeStatus.latestQrReceivedAtMs, bridgeStatus.latestQrTimeoutSecs) {
        mutableIntStateOf(
            resolveQrRemainingSeconds(
                receivedAtMs = bridgeStatus.latestQrReceivedAtMs,
                timeoutSecs = bridgeStatus.latestQrTimeoutSecs,
                nowMs = System.currentTimeMillis()
            )
        )
    }
    LaunchedEffect(bridgeStatus.latestQrCode, bridgeStatus.latestQrReceivedAtMs, bridgeStatus.latestQrTimeoutSecs) {
        if (bridgeStatus.latestQrCode.isNullOrBlank() || bridgeStatus.latestQrReceivedAtMs <= 0L) {
            qrRemainingSecs = 0
            return@LaunchedEffect
        }
        while (true) {
            val rem = resolveQrRemainingSeconds(
                receivedAtMs = bridgeStatus.latestQrReceivedAtMs,
                timeoutSecs = bridgeStatus.latestQrTimeoutSecs,
                nowMs = System.currentTimeMillis()
            )
            qrRemainingSecs = rem
            if (rem <= 0) break
            delay(1_000L)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.appSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (accounts.size > 1) {
                val activeAcc = accounts.firstOrNull { it.id == activeAccountId }
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(100))
                        .background(colors.elevatedBar)
                        .border(1.dp, colors.divider, RoundedCornerShape(100))
                        .clickable(enabled = !isSwitchingAccount) { showAccountSwitcherSheet = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ManageAccounts,
                        contentDescription = null,
                        tint = colors.brightGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${activeAcc?.displayTitle ?: "Account"} · Switch (${accounts.size})",
                        color = colors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))

            Image(
                painter = painterResource(R.drawable.wupp_logo),
                contentDescription = "Wupp",
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.link_title),
                color = colors.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.link_subtitle),
                color = colors.textSecondary,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Recovery card if WhatsApp logged out a View Once mobile pairing session
            if (bridgeStatus.earlyKickAfterViewOncePair && viewOncePairingProfile.isViewOnceCompatible) {
                val fallback = viewOncePairingProfile.nextFallback()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFFFB300).copy(alpha = if (colors.isDark) 0.14f else 0.12f))
                        .border(1.dp, Color(0xFFFFB300).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WhatsApp disconnected ${viewOncePairingProfile.shortTitle}",
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = buildString {
                            if (!bridgeStatus.lastError.isNullOrBlank()) {
                                append(bridgeStatus.lastError)
                                append(". ")
                            }
                            append("Try the next fallback profile (or WA Business if your main phone runs WhatsApp Business), or return to Standard Mode.")
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSelectViewOncePairingProfile(fallback) },
                            enabled = !isSwitchingPairingProfile,
                            shape = RoundedCornerShape(100),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Try ${fallback.shortTitle}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismissViewOnceWarnings()
                                onSelectViewOncePairingProfile(ViewOncePairingProfile.STANDARD)
                            },
                            enabled = !isSwitchingPairingProfile,
                            shape = RoundedCornerShape(100),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Standard Mode",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // View Once Compatible Mode (QR-Only) card right on the link screen
            val segBorder = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.divider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.elevatedBar)
                    .border(0.8.dp, if (isQrOnly) colors.accentGreen.copy(alpha = 0.45f) else segBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isSwitchingPairingProfile) {
                            val next = if (isQrOnly) ViewOncePairingProfile.STANDARD else ViewOncePairingProfile.ANDROID_COMPANION
                            onSelectViewOncePairingProfile(next)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (isQrOnly) colors.accentGreen else colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "View Once Mode (QR Only)",
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isQrOnly) {
                                "${viewOncePairingProfile.title} · Phone code disabled"
                            } else {
                                "Turn on to receive live View Once photos & videos via QR"
                            },
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = isQrOnly,
                        enabled = !isSwitchingPairingProfile,
                        onCheckedChange = { checked ->
                            val next = if (checked) ViewOncePairingProfile.ANDROID_COMPANION else ViewOncePairingProfile.STANDARD
                            onSelectViewOncePairingProfile(next)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.accentGreen
                        )
                    )
                }

                if (isQrOnly) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ViewOncePairingProfile.VIEW_ONCE_PROFILES.forEach { profile ->
                            val active = viewOncePairingProfile == profile
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100))
                                    .background(
                                        if (active) colors.accentGreen.copy(alpha = if (colors.isDark) 0.24f else 0.16f)
                                        else colors.appSurface
                                    )
                                    .border(
                                        width = if (active) 1.dp else 0.7.dp,
                                        color = if (active) colors.accentGreen else colors.divider,
                                        shape = RoundedCornerShape(100)
                                    )
                                    .clickable(enabled = !isSwitchingPairingProfile && !active) {
                                        onSelectViewOncePairingProfile(profile)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = profile.shortTitle,
                                    color = if (active) colors.accentGreen else colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    Text(
                        text = viewOncePairingProfile.subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean segmented pill control (QR code vs Phone number) — locked to QR when View Once mode is ON
            if (isQrOnly) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.brightGreen.copy(alpha = 0.12f))
                        .border(1.dp, colors.brightGreen.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = colors.brightGreen,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "QR scan required for View Once mode. On a single phone? Tap Share QR below to display it on another screen.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.elevatedBar)
                        .border(0.65.dp, segBorder, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val modes = listOf(
                        Triple(0, Icons.Rounded.QrCode2, stringResource(R.string.link_mode_qr)),
                        Triple(1, Icons.Rounded.PhoneAndroid, stringResource(R.string.link_mode_phone))
                    )
                    modes.forEach { (idx, icon, label) ->
                        val active = selectedMode == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) colors.accentGreen.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                                    else Color.Transparent
                                )
                                .clickable { selectedMode = idx }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (active) colors.accentGreen else colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                color = if (active) colors.accentGreen else colors.textSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            AnimatedContent(
                targetState = if (isQrOnly) 0 else selectedMode,
                label = "link_mode"
            ) { mode ->
                if (mode == 0) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(258.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White)
                                .border(
                                    width = if (isQrOnly) 1.5.dp else 1.dp,
                                    color = if (isQrOnly) colors.accentGreen.copy(alpha = 0.55f) else colors.divider,
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (qrBitmap != null && !isSwitchingPairingProfile && bridgeStatus.connectionState != "SWITCHING_PROFILE") {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "WhatsApp Link QR Code",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    ContainedLoadingIndicator(
                                        containerColor = Color(0xFFE7F8F2),
                                        indicatorColor = Color(0xFF00A884),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = when {
                                            isSwitchingPairingProfile || bridgeStatus.connectionState == "SWITCHING_PROFILE" ->
                                                "Switching to ${viewOncePairingProfile.shortTitle}…"
                                            !bridgeStatus.lastError.isNullOrBlank() ->
                                                bridgeStatus.lastError
                                            bridgeStatus.connectionState == "CONNECTED" || bridgeStatus.connectionState == "PAIRED" ->
                                                "Finishing link..."
                                            else ->
                                                "Generating QR code..."
                                        },
                                        color = if (!bridgeStatus.lastError.isNullOrBlank() && !isSwitchingPairingProfile && bridgeStatus.connectionState != "SWITCHING_PROFILE") {
                                            Color(0xFFB71C1C)
                                        } else {
                                            Color(0xFF3B4A54)
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Live QR countdown bar
                        if (qrBitmap != null && !isSwitchingPairingProfile && bridgeStatus.latestQrTimeoutSecs > 0) {
                            val fraction = (qrRemainingSecs.toFloat() / bridgeStatus.latestQrTimeoutSecs.coerceAtLeast(1).toFloat())
                                .coerceIn(0f, 1f)
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier.width(236.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = if (qrRemainingSecs <= 4) Color(0xFFFFB300) else colors.accentGreen,
                                    trackColor = colors.divider.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(100))
                                )
                                Text(
                                    text = if (qrRemainingSecs > 0) {
                                        "${viewOncePairingProfile.shortTitle} · Refreshes in ${qrRemainingSecs}s"
                                    } else {
                                        "Refreshing fresh QR code…"
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // QR helper action bar: Reload, Brighten, Share QR
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QrActionPill(
                                icon = Icons.Rounded.Refresh,
                                label = "Reload",
                                active = false,
                                enabled = !isSwitchingPairingProfile,
                                onClick = onRefreshConnection
                            )
                            QrActionPill(
                                icon = Icons.Rounded.BrightnessHigh,
                                label = if (boostBrightness) "Bright On" else "Brighten",
                                active = boostBrightness,
                                enabled = true,
                                onClick = { boostBrightness = !boostBrightness }
                            )
                            QrActionPill(
                                icon = Icons.Rounded.Share,
                                label = "Share QR",
                                active = false,
                                enabled = qrAndroidBitmap != null && !isSwitchingPairingProfile,
                                onClick = {
                                    qrAndroidBitmap?.let { bmp ->
                                        sharePairingQrImage(context, bmp, viewOncePairingProfile.shortTitle)
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        StepInstructionsCard(
                            steps = if (isQrOnly) {
                                listOf(
                                    "1. Open WhatsApp on your primary phone.",
                                    "2. Tap Menu (or Settings) > Linked devices > Link a device.",
                                    "3. Scan this QR code (use Share QR if you need to open it on another screen)."
                                )
                            } else {
                                listOf(
                                    "1. Open WhatsApp on your primary phone.",
                                    "2. Tap Menu (or Settings) > Linked devices > Link a device.",
                                    "3. Point your phone camera at this QR code."
                                )
                            }
                        )

                        if (!isQrOnly) {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(onClick = { selectedMode = 1 }) {
                                Text(
                                    text = "On this same phone? Link with phone number instead",
                                    color = colors.brightGreen,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.elevatedBar)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Enter your phone number",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Include your full country code without leading zeros or symbols (for example 923001234567 or +15551234567).",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )

                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("Phone number") },
                                placeholder = { Text("+92 300 1234567") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accentGreen,
                                    unfocusedBorderColor = colors.divider,
                                    focusedLabelColor = colors.accentGreen,
                                    cursorColor = colors.accentGreen,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    awaitingCode = true
                                    onPairPhone(phoneInput) { code ->
                                        awaitingCode = false
                                        if (code.isNotBlank()) {
                                            requestedCode = code
                                        }
                                    }
                                },
                                enabled = phoneInput.count { it.isDigit() } >= 7 && !awaitingCode,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                if (awaitingCode) {
                                    LoadingIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = "Get linking code",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (!activePairCode.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            val formattedCode = activePairCode.trim().replace("-", "")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.pillActiveBg)
                                    .border(1.dp, colors.accentGreen.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Enter code on WhatsApp",
                                    color = colors.pillActiveText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (formattedCode.length == 8) {
                                        "${formattedCode.substring(0, 4)} - ${formattedCode.substring(4)}"
                                    } else {
                                        activePairCode
                                    },
                                    color = colors.textPrimary,
                                    fontFamily = mono,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.appSurface.copy(alpha = 0.6f))
                                        .clickable {
                                            clipboard.setText(AnnotatedString(activePairCode))
                                            Toast.makeText(context, "Linking code copied", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy linking code",
                                            tint = colors.accentGreen,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Copy code",
                                            color = colors.accentGreen,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        StepInstructionsCard(
                            steps = listOf(
                                "1. Tap the \"Enter code to link new device\" notification from WhatsApp.",
                                "2. Or open WhatsApp > Linked devices > Link a device > Link with phone number instead.",
                                "3. Enter the 8-character code shown above."
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(18.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "End-to-end encrypted · Stored privately on your device",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        }
    }

    if (showAccountSwitcherSheet) {
        AccountSwitcherSheet(
            accounts = accounts,
            activeAccountId = activeAccountId,
            isSwitching = isSwitchingAccount,
            onSelectAccount = onSwitchAccount,
            onAddAccount = onAddAccount,
            onRenameAccount = onRenameAccount,
            onRemoveAccount = onRemoveAccount,
            onDismiss = { showAccountSwitcherSheet = false }
        )
    }
}

@Composable
private fun StepInstructionsCard(steps: List<String>) {
    val colors = LocalWaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.elevatedBar.copy(alpha = 0.7f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEach { line ->
            Text(
                text = line,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun QrActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(100))
            .background(
                if (active) colors.accentGreen.copy(alpha = if (colors.isDark) 0.24f else 0.16f)
                else colors.elevatedBar
            )
            .border(
                width = 0.8.dp,
                color = if (active) colors.accentGreen else colors.divider,
                shape = RoundedCornerShape(100)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (!enabled) colors.textSecondary.copy(alpha = 0.45f)
            else if (active) colors.accentGreen else colors.accentGreen,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = if (!enabled) colors.textSecondary.copy(alpha = 0.45f)
            else if (active) colors.accentGreen else colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(matrix.width * matrix.height)
        val fg = AndroidColor.BLACK
        val bg = AndroidColor.WHITE
        for (y in 0 until matrix.height) {
            val offset = y * matrix.width
            for (x in 0 until matrix.width) {
                pixels[offset + x] = if (matrix.get(x, y)) fg else bg
            }
        }
        Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        }
    }.getOrNull()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

