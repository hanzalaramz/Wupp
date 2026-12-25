package com.wa.beastclient.core.service

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.data.media.AvatarDirIndex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Group notifications show each sender's own picture (#804). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotificationSendersTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val ali = "111@s.whatsapp.net"
    private val sara = "222@lid"

    private fun picture(name: String, color: Int): String {
        val file = File(context.filesDir, name).apply { parentFile?.mkdirs() }
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private fun message(jid: String, name: String, at: Long, picture: String? = null) =
        NotificationHistoryEntry(name, "Hi", at, isSelf = false, senderJid = jid, senderPicture = picture)

    /** Colour near the top of the picture, clear of the letter in the middle of an initial. */
    private fun Person?.colour(): Int {
        val bitmap = this!!.icon!!.loadDrawable(context)!!.toBitmap()
        return bitmap.getPixel(bitmap.width / 2, bitmap.height / 12)
    }

    @Test
    fun eachSenderHasTheirOwnPicture() {
        val entries = listOf(
            message(ali, "Ali", 1, picture("ali.png", Color.RED)),
            message(sara, "Sara", 2, picture("sara.png", Color.BLUE)),
            NotificationHistoryEntry("You", "Hello", 3, isSelf = true)
        )
        val people = notificationSenders(entries, "Family")
        assertEquals(setOf(ali, sara), people.keys)

        // What Android gets in the end.
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build()).setGroupConversation(true)
        entries.forEach { style.addMessage(it.text, it.timestamp, people[it.senderKey]) }
        val posted = NotificationCompat.Builder(context, "messages")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setStyle(style)
            .build()
        val shown = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted)!!.messages
        assertEquals(listOf("Ali", "Sara"), shown.take(2).map { it.person?.name })
        assertEquals(Color.RED, shown[0].person.colour())
        assertEquals(Color.BLUE, shown[1].person.colour())
    }

    @Test
    fun olderMessagesGetThePictureTooOnceItIsKnown() {
        val people = notificationSenders(
            listOf(message(ali, "Ali", 1), message(ali, "Ali", 2, picture("ali.png", Color.RED)), message(ali, "Ali", 3)),
            "Family"
        )
        assertEquals(1, people.size)
        assertEquals(Color.RED, people[ali].colour())
    }

    @Test
    fun noPictureShowsAnInitial() {
        val missing = File(context.filesDir, "gone.png").absolutePath
        val people = notificationSenders(listOf(message(ali, "Ali", 1), message(sara, "", 2, missing)), "Family")
        assertNotEquals(Color.TRANSPARENT, people[ali].colour())
        assertNotEquals(Color.TRANSPARENT, people[sara].colour())
        assertEquals("Family", people[sara]!!.name)
    }

    @Test
    fun aPictureThatArrivesLaterGoesOnThatPersonsMessagesOnly() {
        val entries = listOf(
            message(ali, "Ali", 1),
            message(sara, "Sara", 2),
            NotificationHistoryEntry("You", "Hello", 3, isSelf = true)
        )
        // Saved under the phone number, but the message came from the other id.
        val updated = entries.withSenderPicture(setOf("222@s.whatsapp.net", sara), "/sara.jpg")!!
        assertEquals(listOf(null, "/sara.jpg", null), updated.map { it.senderPicture })
        assertNull("nothing left to change", updated.withSenderPicture(setOf(sara), "/sara.jpg"))
        assertNull("not in this chat", entries.withSenderPicture(setOf("333@lid"), "/x.jpg"))
    }

    @Test
    fun findsTheSavedPictureOfSomeoneWhoIsNotAContact() {
        // Named the way the bridge saves them (avatar_file_path in meta_db.rs).
        val saved = picture("media/avatars/af63dc4c8601ec8c_333_s.whatsapp.net.jpg", Color.GREEN)
        assertEquals(saved, AvatarDirIndex.find(context, "333")?.absolutePath)
        assertNull(AvatarDirIndex.find(context, "33"))
    }
}
