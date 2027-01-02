package com.wa.beastclient.samples

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.MessageReactionEntity
import com.wa.beastclient.data.db.PollEntity
import com.wa.beastclient.data.db.StatusEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.data.media.EagerMediaVault
import java.io.File

/** Made-up people and chats with every kind of message. Nobody here exists. */
internal class SampleChats(private val app: Context, private val dao: WaDao) {
    private val now = System.currentTimeMillis()
    private val photos by lazy { List(8) { photo("sample_$it", 960, if (it % 3 == 0) 1280 else 720, it) } }

    suspend fun fill() {
        val faces = List(PEOPLE.size) { photo("face_$it", 320, 320, it + 3) }
        dao.upsertContacts(PEOPLE.mapIndexed { i, name -> ContactEntity(jid = person(i), name = name, avatarPath = faces[i].path, isSaved = true) })

        val chats = List(CHATS) { i -> chat(i, faces) } + List(6) { channel(it) }
        val messages = chats.flatMapIndexed { i, chat ->
            when (chat.jid) {
                GROUP -> conversation(chat, 220)
                person(0) -> conversation(chat, 160)
                else -> conversation(chat, if (i < 12) 25 else 2)
            }
        }
        dao.insertHistorySyncBatch(chats, messages)
        // History keeps its own idea of pins, unread counts and groups, so set those last.
        chats.forEach { chat ->
            val last = messages.last { it.chatJid == chat.jid }
            dao.upsertChat(chat.copy(lastMessageId = last.id, lastMessagePreview = last.body, lastMessageType = last.msgType, lastMessageTimestamp = last.timestamp))
        }
        messages.filter { it.msgType == "POLL" }.forEach {
            dao.upsertPoll(PollEntity(messageId = it.id, chatJid = it.chatJid, optionsJson = """["Pizza","Pasta","Salad"]"""))
        }
        messages.filter { it.msgType == "TEXT" && it.chatJid == GROUP }.takeLast(40).filterIndexed { i, _ -> i % 4 == 0 }.forEach {
            dao.upsertReaction(MessageReactionEntity(messageId = it.id, actor = person(2), emoji = "👍", updatedAt = it.timestamp))
        }
        dao.upsertStatuses(
            List(5) {
                StatusEntity(
                    id = "sample_status_$it", senderJid = person(it), senderName = PEOPLE[it], caption = "A nice day",
                    mimeType = "image/jpeg", localMediaPath = photos[it].path, timestamp = now - (it + 1) * 1_800_000L
                )
            }
        )
    }

    /** One more message in the open group, the way a received one is stored. */
    suspend fun receiveOne() {
        val message = message("sample_live_$now", GROUP, 1, fromMe = false, at = now, body = "See you all there 👋")
        dao.upsertIncomingMessageAndRefreshChat(message, chatNameHint = GROUP_NAME, isGroup = true, incrementUnread = false)
    }

    private fun chat(i: Int, faces: List<File>): ChatEntity {
        val isGroup = i == 1 || (i > 2 && i % 6 == 0)
        val who = if (i == 0) 0 else i % PEOPLE.size
        return ChatEntity(
            jid = when {
                i == 1 -> GROUP
                isGroup -> "1203630000000%05d@g.us".format(i)
                i < PEOPLE.size -> person(i)
                else -> "1555030%04d@s.whatsapp.net".format(i)
            },
            name = when {
                i == 1 -> GROUP_NAME
                isGroup -> "Group $i"
                i < PEOPLE.size -> PEOPLE[i]
                else -> "${PEOPLE[who].substringBefore(' ')} $i"
            },
            avatarPath = if (i % 3 == 2) null else faces[who].path,
            isGroup = isGroup,
            isPinned = i < 2,
            pinOrder = if (i < 2) 10L - i else 0L,
            isMuted = i % 9 == 4,
            isFavorite = i % 11 == 3,
            isArchived = i >= CHATS - 4,
            unreadCount = if (i in 2..14 && i % 3 == 0) i else 0,
            lastMessageTimestamp = now - i * 3_400_000L
        )
    }

    private fun channel(i: Int) = ChatEntity(
        jid = "1203631111111%05d@newsletter".format(i), name = "Channel ${i + 1}", avatarPath = photos[i].path,
        unreadCount = if (i % 2 == 0) 3 else 0, lastMessageTimestamp = now - i * 5_000_000L
    )

    private fun conversation(chat: ChatEntity, count: Int): List<MessageEntity> = List(count) { i ->
        val age = count - 1 - i
        val at = chat.lastMessageTimestamp - age * (if (count > 50) 900_000L else 7_200_000L)
        val fromMe = !chat.jid.endsWith("@newsletter") && i % 5 in 2..3
        val sender = if (chat.isGroup) (i / 2) % PEOPLE.size else chat.jid.let { j -> PEOPLE.indices.firstOrNull { person(it) == j } ?: 0 }
        val id = "sample_${chat.jid.substringBefore('@')}_$i"
        val base = message(id, chat.jid, sender, fromMe, at, TEXTS[i % TEXTS.size]).let {
            if (chat.isGroup || fromMe) it else it.copy(senderJid = chat.jid, senderName = chat.name)
        }
        if (count < 20) return@List base
        when (i % 20) {
            1 -> base.copy(quotedId = "sample_${chat.jid.substringBefore('@')}_${i - 1}", quotedSender = person(sender), quotedBody = TEXTS[(i - 1) % TEXTS.size])
            3 -> photoMessage(base, i, "Look at this")
            5 -> base.copy(msgType = "PTT", body = "", mimeType = "audio/ogg", durationSec = 9, waveformCsv = WAVE, localMediaPath = voice().path)
            7 -> base.copy(msgType = "DOCUMENT", body = "Plan $i.pdf", mimeType = "application/pdf", fileSize = 88_000)
            // Four photos in a row from one person show as an album.
            8, 9, 10, 11 -> photoMessage(base, i, "").copy(
                isFromMe = false, senderJid = person(1), senderName = PEOPLE[1], timestamp = at - (i % 20 - 8) * 890_000L
            )
            13 -> base.copy(msgType = "POLL", body = "Where shall we eat?")
            14 -> base.copy(body = "🎉")
            15 -> base.copy(isEdited = true, editedAt = at, reactionSummary = "❤️ 2")
            16 -> base.copy(msgType = "LOCATION", body = "51.50740, -0.12780 (The café)")
            17 -> base.copy(msgType = "CALL", body = if (i % 40 == 17) "Missed voice call" else "Voice call (2:10)")
            18 -> base.copy(body = "More about it: https://example.com/trip?page=$i", isForwarded = true)
            19 -> base.copy(isDeletedBySender = !fromMe, deletedAt = if (fromMe) 0L else at)
            else -> base
        }
    }.sortedBy { it.timestamp }

    private fun photoMessage(base: MessageEntity, i: Int, caption: String): MessageEntity {
        val file = photos[i % photos.size]
        return base.copy(
            msgType = "IMAGE", body = caption, mimeType = "image/jpeg", localMediaPath = file.path, fileSize = file.length(),
            mediaWidth = 960, mediaHeight = if (i % photos.size % 3 == 0) 1280 else 720
        )
    }

    private fun message(id: String, chat: String, sender: Int, fromMe: Boolean, at: Long, body: String) = MessageEntity(
        id = id, chatJid = chat, senderJid = if (fromMe) ME else person(sender), senderName = if (fromMe) "Me" else PEOPLE[sender],
        isFromMe = fromMe, timestamp = at, body = body, deliveryStatus = "READ"
    )

    private fun voice(): File = File(EagerMediaVault.mediaDir(app), "sample_voice.wav").also {
        if (!it.exists()) EagerMediaVault.generateSpeechCadenceWav(it, durationSec = 9)
    }

    private fun photo(name: String, width: Int, height: Int, seed: Int): File {
        val file = File(EagerMediaVault.mediaDir(app), "$name.jpg")
        if (file.exists()) return file
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val from = android.graphics.Color.HSVToColor(floatArrayOf(seed * 47f % 360, 0.5f, 0.8f))
        val to = android.graphics.Color.HSVToColor(floatArrayOf((seed * 47f + 70) % 360, 0.6f, 0.45f))
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), from, to, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        paint.color = 0x55FFFFFF
        repeat(6) { canvas.drawCircle(width * ((seed + it * 3) % 10) / 10f, height * ((seed * 2 + it) % 7) / 7f, width / 7f, paint) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bitmap.recycle()
        return file
    }

    internal companion object {
        const val ME = "15550100009@s.whatsapp.net"
        const val GROUP = "120363000000000001@g.us"
        const val GROUP_NAME = "Weekend trip"
        private const val CHATS = 90
        private const val WAVE = "3,9,20,31,18,7,25,30,12,5,8,22,28,14,6,19,27,11,4,16,24,9,3,12"
        private val PEOPLE = listOf("Sara Lind", "Omar Khan", "Mina Park", "Leo Costa", "Ava Berg", "Noah Weiss", "Lina Haddad", "Tom Reed", "Ines Silva", "Yuki Mori")
        private val TEXTS = listOf(
            "Hey, are we still on for Saturday?",
            "Yes!",
            "I can bring the tent and the small cooker. Someone else should take care of food, because last time we ended up with three bags of crisps and nothing for breakfast.",
            "Haha true 😂",
            "*Meeting point:* the station at _9:15_, platform 4",
            "Ok",
            "Does anyone know how the weather will be?",
            "It looks dry in the morning, with some rain later. I'd pack a jacket.",
            "👍",
            "Here is the list:\n1. Water\n2. Torch\n3. Warm socks\n4. Something to read",
            "I'll be ten minutes late",
            "No problem, we'll wait"
        )

        fun person(i: Int) = "1555010%04d@s.whatsapp.net".format(100 + i)
    }
}
