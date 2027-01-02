package com.wa.beastclient.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.core.service.BusinessInfo
import com.wa.beastclient.core.service.BusinessInfoStore
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/** A shop's chat, drawn with the real chat screen on a real database, to compare with WhatsApp. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-420dpi")
class BusinessChatScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    /** A new shop for every test: they share one database. */
    private val shop = "155501${1000 + ++shops}@s.whatsapp.net"

    /** A made-up advert, so no real shop's picture is in the repo. */
    private fun advert(): String {
        val bitmap = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 640f, 640f, 0xFF7A1010.toInt(), 0xFFC9452B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 640f, 640f, paint)
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(440f, 250f, 120f, paint)
        return File(folder.root, "advert.png").apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.path
    }

    private fun offer(id: String, daysAgo: Int, body: String, picture: String): MessageEntity {
        val at = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 24)
        }.timeInMillis
        val json = org.json.JSONObject()
            .put("body", body)
            .put("buttons", org.json.JSONArray().put(
                org.json.JSONObject().put("kind", "url").put("label", "Shop the Sale").put("value", "https://www.nova-shop.example/sale")
            ))
        return MessageEntity(
            id = "$shop$id", chatJid = shop, senderJid = shop, senderName = "Nova", timestamp = at,
            body = body, msgType = "INTERACTIVE", mimeType = "image/png", localMediaPath = picture,
            mediaWidth = 640, mediaHeight = 640, interactiveJson = json.toString(), deliveryStatus = "READ"
        )
    }

    private fun open(
        mode: WuppThemeMode,
        business: BusinessInfo? = BusinessInfo(verified = true, callable = false),
        fontScale: Float = 1f,
        rtl: Boolean = false,
        waitFor: String = "Shop the Sale",
        messages: (String) -> List<MessageEntity> = { picture ->
            listOf(offer("b1", 12, SHORT, picture), offer("b2", 3, LONG, picture))
        }
    ) {
        BusinessInfoStore.remember(shop, business)
        val picture = advert()
        runBlocking {
            val dao = WaUiDatabase.getInstance(app).waDao()
            dao.upsertChat(ChatEntity(jid = shop, name = "Nova", lastMessageTimestamp = 2_000, lastMessagePreview = "Sale"))
            messages(picture).forEach { dao.upsertMessage(it) }
        }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                WuppTheme(themeMode = mode, chatFontScale = fontScale, assetManager = LocalContext.current.assets) {
                    ChatScreen(chatJid = shop, viewModel = viewModel, onBack = {}, ui = rememberChatScreenState(shop, viewModel))
                }
            }
        }
        composeRule.waitUntil("the offer never showed up", 10_000) {
            composeRule.onAllNodesWithText(waitFor).fetchSemanticsNodes().isNotEmpty()
        }
        // Pictures are read in the background.
        repeat(6) {
            composeRule.waitForIdle()
            Thread.sleep(150)
        }
    }

    private fun shoot(name: String) =
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/business_chat_$name.png")

    private fun count(text: String) = composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    @Test
    fun aBigShopHasItsTickAndNoCallButtons() {
        open(WuppThemeMode.DARK)
        shoot("dark")
        composeRule.onNodeWithText("Business Account").assertExists()
        composeRule.onNodeWithContentDescription("Verified").assertExists()
        composeRule.onNodeWithContentDescription("Voice call").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Video call").assertDoesNotExist()
    }

    @Test
    fun aSmallShopCanBeCalled() {
        open(WuppThemeMode.AMOLED, BusinessInfo(verified = false, callable = true))
        shoot("amoled")
        composeRule.onNodeWithText("Business Account").assertExists()
        composeRule.onNodeWithContentDescription("Verified").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Voice call").assertExists()
    }

    @Test
    fun anyoneElseHasANormalHeader() {
        open(WuppThemeMode.LIGHT, business = null)
        shoot("light")
        composeRule.onNodeWithText("Business Account").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Voice call").assertExists()
    }

    @Test
    fun readMoreOpensTheWholeOffer() {
        open(WuppThemeMode.DARK) { listOf(offer("b2", 3, LONG, it)) }
        assertEquals(1, count("Read more"))
        assertEquals(0, count("midnight tonight"))
        val text = composeRule.onNodeWithText("Read more", substring = true)
        val actions = text.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        composeRule.runOnUiThread { actions.single { it.label == "Read more" }.action() }
        composeRule.waitForIdle()
        assertEquals(0, count("Read more"))
        assertEquals(1, count("midnight tonight"))
        shoot("opened")
    }

    @Test
    fun rightToLeft() {
        open(WuppThemeMode.DARK, rtl = true) { listOf(offer("b2", 3, ARABIC, it)) }
        shoot("rtl")
        assertEquals(1, count("Read more"))
    }

    @Test
    fun rightToLeftWithoutAPicture() {
        open(WuppThemeMode.DARK, rtl = true, messages = ::cardsWithoutAPicture)
        shoot("rtl_no_picture")
    }

    @Test
    fun largeText() {
        open(WuppThemeMode.DARK, fontScale = 1.4f) { listOf(offer("b2", 3, LONG, it)) }
        shoot("large_text")
        assertEquals(1, count("Read more"))
    }

    @Test
    fun onlyAReceivedMessageWithButtonsLooksLikeABusiness() = runBlocking {
        val dao = WaUiDatabase.getInstance(app).waDao()
        val offer = offer("b1", 1, SHORT, "")
        assertEquals(false, dao.hasRecentBusinessMessage(shop))
        dao.upsertMessage(offer.copy(id = "$shop-text", msgType = "TEXT"))
        dao.upsertMessage(offer.copy(id = "$shop-mine", isFromMe = true))
        assertEquals(false, dao.hasRecentBusinessMessage(shop))
        dao.upsertMessage(offer)
        assertEquals(true, dao.hasRecentBusinessMessage(shop))
    }

    @Test
    fun withoutAPicture() {
        open(WuppThemeMode.DARK, messages = ::cardsWithoutAPicture)
        shoot("no_picture")
    }

    private fun cardsWithoutAPicture(picture: String): List<MessageEntity> {
        val words = offer("b3", 1, "", picture).copy(mimeType = "", localMediaPath = null, mediaWidth = 0, mediaHeight = 0)
        fun card(id: String, json: String) = words.copy(id = shop + id, interactiveJson = json, timestamp = words.timestamp + id.hashCode())
        return listOf(
            card("w1", """{"body":"Your order is on its way."}"""),
            card("w2", """{"header":"Order #42","body":"Your parcel arrives *today*.","footer":"Reply STOP to opt out",
                "buttons":[{"kind":"url","label":"Track parcel","value":"https://nova-shop.example/t"},
                {"kind":"call","label":"Call us","value":"15550102030"}]}""")
                .copy(quotedId = "q", quotedSender = shop, quotedBody = "Where is my order?"),
            card("w3", """{"body":"Pick a time","needsPhone":true,
                "list":{"button":"See times","sections":[{"title":"Today","rows":[{"title":"9:00"}]}]}}"""),
            card("w4", """{"body":"Deals for you","cards":[
                {"header":"Shoes","body":"Half price","buttons":[{"kind":"url","label":"Shop the Sale","value":"https://s.example"}]},
                {"header":"Bags","body":"New in","buttons":[{"kind":"url","label":"Buy","value":"https://s.example"}]}]}""")
        )
    }

    private companion object {
        var shops = 0

        const val SHORT = "*Nova Winter Finale:*\nEverything is half price this week."
        const val LONG = "*Nova Wednesday is live* 🛍️\nGet flat 50% OFF on the NOVA website with code *NOVAWEDNESDAY* " +
            "(up to PKR 2,000 off). \nValid on COD and prepaid orders till midnight tonight."
        const val ARABIC = "*عروض نوفا بدأت*\nاحصل على خصم خمسين بالمئة على كل المنتجات في موقعنا مع الرمز *NOVA* " +
            "حتى نهاية الأسبوع، والتوصيل مجاني لكل الطلبات داخل المدينة. العرض صالح للدفع عند الاستلام وللطلبات المدفوعة مسبقًا."
    }
}
