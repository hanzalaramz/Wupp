package com.wa.beastclient.ui.screens

import androidx.compose.material.icons.outlined.Group
import androidx.compose.runtime.Immutable
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.domain.contacts.DeviceContactFallbackResolver
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.ui.QuotedSenderMeta
import com.wa.beastclient.ui.ResolvedParticipantUi
import java.util.Locale

/** How a sender is shown: name, the number beside an unsaved one, and what picks the name's color. */
@Immutable
internal data class SenderDisplayInfo(
    val primary: String,
    val secondaryPhone: String = "",
    val keyForColor: String = primary
)

internal fun isMeaningfulDisplayName(candidate: String?, jid: String = ""): Boolean {
    val t = candidate?.trim().orEmpty()
    if (t.isBlank() || t.contains("@")) return false
    val bare = t.removePrefix("+").replace(" ", "").replace("-", "")
    if (bare.isNotEmpty() && bare.all { it.isDigit() }) {
        val jidUser = jid.substringBefore("@")
        if (bare == jidUser || bare.length >= 7) return false
    }
    return true
}

private fun formatIntlPhone(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.isBlank()) return ""
    // Same layout as the chat list (the old copy cut 3-digit country codes, #395).
    return DeviceContactFallbackResolver.formatIntlPhoneCompact(digits).ifBlank { "+$digits" }
}

internal fun extractAvatarInitialChar(displayName: String): String? {
    val cleaned = displayName.removePrefix("~").trim()
    if (cleaned.isBlank() || cleaned.startsWith("+")) return null
    val cp = cleaned.codePointAt(0)
    if (Character.isDigit(cp)) return null
    return String(Character.toChars(cp)).uppercase(Locale.getDefault())
}

internal fun resolveSenderDisplayInfo(
    rawJidOrText: String,
    explicitName: String,
    isSelf: Boolean,
    participantMeta: Map<String, ResolvedParticipantUi>,
    chatsByJid: Map<String, ChatEntity>,
    senderPushByJid: Map<String, String>,
    isGroupAnnounceLocked: Boolean = false,
    contactsByJid: Map<String, ContactEntity> = emptyMap(),
    lidToPn: Map<String, String> = WaRealtimeService.persistedLidToPn
): SenderDisplayInfo {
    if (isSelf) return SenderDisplayInfo(primary = appString(R.string.ui_call_you), keyForColor = rawJidOrText)
    val jid = ParticipantDisplayResolver.stripDevice(rawJidOrText)
    if (jid.endsWith("@g.us", ignoreCase = true) ||
        DeviceContactFallbackResolver.isGroupJidLikeIdentifier(jid)
    ) {
        return SenderDisplayInfo(primary = "", keyForColor = jid.ifBlank { "group" })
    }
    val meta = ParticipantDisplayResolver.lookupMeta(jid, participantMeta, lidToPn)
    val canonicalJid = ParticipantDisplayResolver.resolveCanonicalJid(jid, meta, lidToPn)
    val altJid = ParticipantDisplayResolver.resolveAltJid(jid, canonicalJid, meta, lidToPn)
    val chatMatch = chatsByJid[canonicalJid]
        ?: chatsByJid[jid]
        ?: altJid.takeIf { it.isNotBlank() }?.let { chatsByJid[it] }
    val contactMatch = contactsByJid[canonicalJid]
        ?: contactsByJid[jid]
        ?: altJid.takeIf { it.isNotBlank() }?.let { contactsByJid[it] }

    val savedName = sequenceOf(
        meta?.savedName,
        contactMatch?.takeIf { it.isSaved }?.name
    ).firstOrNull { !it.isNullOrBlank() && isMeaningfulDisplayName(it, canonicalJid) && isMeaningfulDisplayName(it, jid) }.orEmpty()
    val pushName = sequenceOf(
        explicitName.takeIf { isMeaningfulDisplayName(it, canonicalJid) && isMeaningfulDisplayName(it, jid) },
        meta?.pushName?.takeIf { isMeaningfulDisplayName(it, canonicalJid) && isMeaningfulDisplayName(it, jid) },
        senderPushByJid[canonicalJid]?.takeIf { isMeaningfulDisplayName(it, canonicalJid) },
        senderPushByJid[jid]?.takeIf { isMeaningfulDisplayName(it, jid) },
        altJid.takeIf { it.isNotBlank() }?.let { senderPushByJid[it]?.takeIf { n -> isMeaningfulDisplayName(n, it) } },
        contactMatch?.name?.takeIf { isMeaningfulDisplayName(it, canonicalJid) && isMeaningfulDisplayName(it, jid) },
        chatMatch?.name?.takeIf { isMeaningfulDisplayName(it, canonicalJid) && isMeaningfulDisplayName(it, jid) }
    ).firstOrNull().orEmpty()

    val rawPhone = when {
        !meta?.phone.isNullOrBlank() -> meta.phone
        canonicalJid.endsWith("@s.whatsapp.net") -> canonicalJid.substringBefore("@")
        jid.endsWith("@s.whatsapp.net") -> jid.substringBefore("@")
        altJid.endsWith("@s.whatsapp.net") -> altJid.substringBefore("@")
        else -> {
            val bare = jid.removePrefix("+")
            if (jid.all { it.isDigit() || it == '+' } && bare.length in 7..13 && !jid.endsWith("@lid")) bare else ""
        }
    }
    val formattedPhone = formatIntlPhone(rawPhone)
    val colorKeyBase = canonicalJid.ifBlank { jid }

    return when {
        savedName.isNotBlank() ->
            SenderDisplayInfo(primary = savedName, keyForColor = colorKeyBase.ifBlank { savedName })
        pushName.isNotBlank() ->
            SenderDisplayInfo(primary = "~ $pushName", secondaryPhone = formattedPhone, keyForColor = colorKeyBase.ifBlank { pushName })
        formattedPhone.isNotBlank() ->
            SenderDisplayInfo(primary = formattedPhone, keyForColor = colorKeyBase.ifBlank { formattedPhone })
        jid.endsWith("@lid") || canonicalJid.endsWith("@lid") -> {
            val tail = jid.substringBefore("@").takeLast(4)
            SenderDisplayInfo(primary = if (tail.isNotBlank()) "~ User · …$tail" else "~ User", keyForColor = colorKeyBase)
        }
        jid.contains("@") ->
            SenderDisplayInfo(primary = jid.substringBefore("@"), keyForColor = colorKeyBase)
        jid.isNotBlank() ->
            SenderDisplayInfo(primary = jid, keyForColor = colorKeyBase)
        else ->
            SenderDisplayInfo(
                primary = if (isGroupAnnounceLocked) "Group Admin" else "~ Member",
                keyForColor = if (isGroupAnnounceLocked) "admin" else "participant"
            )
    }
}

/** The name above a quoted message. [quoted] is that message if it's loaded; [quotedMeta] is what was saved about it. */
internal fun resolveQuotedBannerSender(
    msg: ChatMessage,
    isChannel: Boolean,
    channelDisplayName: String,
    quoted: ChatMessage?,
    quotedMeta: QuotedSenderMeta?,
    participantMeta: Map<String, ResolvedParticipantUi>,
    chatsByJid: Map<String, ChatEntity>,
    senderPushByJid: Map<String, String>,
    contactsByJid: Map<String, ContactEntity> = emptyMap(),
    lidToPn: Map<String, String> = WaRealtimeService.persistedLidToPn
): SenderDisplayInfo {
    val rawQuoted = msg.quotedSender.orEmpty().trim()
    if (isChannel && (rawQuoted.isBlank() || rawQuoted == msg.chatJid || rawQuoted.endsWith("@newsletter"))) {
        return SenderDisplayInfo(primary = channelDisplayName.ifBlank { appString(R.string.chat_channel) }, keyForColor = msg.chatJid)
    }
    if (rawQuoted.endsWith("@newsletter")) {
        return SenderDisplayInfo(primary = channelDisplayName.ifBlank { rawQuoted.substringBefore("@") }, keyForColor = rawQuoted)
    }

    val qFromMe = quoted?.isFromMe ?: quotedMeta?.isFromMe ?: false
    val qSenderJidFromMsg = quoted?.senderJid ?: quotedMeta?.senderJid.orEmpty()
    val qSenderNameFromMsg = quoted?.senderName ?: quotedMeta?.senderName.orEmpty()

    val chosenJid = when {
        qSenderJidFromMsg.endsWith("@s.whatsapp.net") -> qSenderJidFromMsg
        rawQuoted.endsWith("@s.whatsapp.net") -> rawQuoted
        qSenderJidFromMsg.contains("@") -> qSenderJidFromMsg
        rawQuoted.isNotBlank() -> rawQuoted
        else -> qSenderJidFromMsg
    }
    val explicitName = if (isMeaningfulDisplayName(qSenderNameFromMsg, chosenJid)) {
        qSenderNameFromMsg
    } else if (!rawQuoted.contains("@") && isMeaningfulDisplayName(rawQuoted, chosenJid)) {
        rawQuoted
    } else ""

    val isSelf = qFromMe || participantMeta[chosenJid]?.isSelf == true || participantMeta[rawQuoted]?.isSelf == true
    return resolveSenderDisplayInfo(
        rawJidOrText = chosenJid,
        explicitName = explicitName,
        isSelf = isSelf,
        participantMeta = participantMeta,
        chatsByJid = chatsByJid,
        senderPushByJid = senderPushByJid,
        contactsByJid = contactsByJid,
        lidToPn = lidToPn
    )
}
