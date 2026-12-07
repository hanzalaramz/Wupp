package com.wa.beastclient.ui.mock

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A design mock of the proposed Settings, drawn only for review. It does not touch the real
 * Settings screen. Screenshots go to build/outputs/roborazzi/settings_mock_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class SettingsRedesignMockTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, dark: Boolean, heightDp: Int, locale: String = "en", content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h${heightDp}dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = if (dark) WuppThemeMode.AMOLED else WuppThemeMode.LIGHT,
                assetManager = LocalContext.current.assets
            ) {
                val p = palette(dark)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (locale == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Box(Modifier.fillMaxSize().background(p.page)) { content() }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/settings_mock_${name}_${if (dark) "dark" else "light"}.png")
    }

    @Test fun homeDark() = shoot("1_home", dark = true, heightDp = 1180) { HomePage(palette(true), EN) }
    @Test fun homeLight() = shoot("1_home", dark = false, heightDp = 1180) { HomePage(palette(false), EN) }
    @Test fun homeArabic() = shoot("1_home_ar", dark = true, heightDp = 1180, locale = "ar") { HomePage(palette(true), AR) }
    @Test fun stealthDark() = shoot("2_stealth", dark = true, heightDp = 1290) { StealthPage(palette(true)) }
    @Test fun stealthLight() = shoot("2_stealth", dark = false, heightDp = 1290) { StealthPage(palette(false)) }
    @Test fun chatsDark() = shoot("3_chats", dark = true, heightDp = 1260) { ChatsPage(palette(true)) }
    @Test fun chatsLight() = shoot("3_chats", dark = false, heightDp = 1260) { ChatsPage(palette(false)) }
    @Test fun searchDark() = shoot("4_search", dark = true, heightDp = 891) { SearchPage(palette(true)) }
    @Test fun searchLight() = shoot("4_search", dark = false, heightDp = 891) { SearchPage(palette(false)) }
}

// ---------------------------------------------------------------- look

private data class Palette(
    val dark: Boolean,
    val page: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val accentSoft: Color,
    val divider: Color
)

@Composable
private fun palette(dark: Boolean): Palette {
    val accent = LocalWaColors.current.accentGreen
    return if (dark) {
        Palette(true, Color(0xFF0B0D0E), Color(0xFF17191C), Color(0xFFE9EDEF), Color(0xFF8D969C), accent, accent.copy(alpha = 0.16f), Color(0xFF23272B))
    } else {
        Palette(false, Color(0xFFF2F4F5), Color(0xFFFFFFFF), Color(0xFF111B21), Color(0xFF667781), accent, accent.copy(alpha = 0.12f), Color(0xFFE6E9EB))
    }
}

private data class Item(
    val icon: ImageVector,
    val title: String,
    val value: String? = null,
    val toggle: Boolean? = null,
    val dot: Boolean = false
)

@Composable
private fun IconDisc(p: Palette, icon: ImageVector, dot: Boolean = false, size: Dp = 40.dp) {
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(p.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = p.accent, modifier = Modifier.size(size * 0.55f))
        }
        if (dot) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(p.card)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF5A5F))
            )
        }
    }
}

@Composable
private fun ItemRow(p: Palette, item: Item) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconDisc(p, item.icon, item.dot)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.value != null) {
                Spacer(Modifier.height(2.dp))
                Text(item.value, color = if (item.dot) p.accent else p.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (item.toggle != null) {
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = item.toggle,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = p.accent,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = if (p.dark) Color(0xFF2A2E33) else Color(0xFFE3E7EA),
                    uncheckedBorderColor = Color.Transparent,
                    uncheckedThumbColor = p.sub
                )
            )
        }
    }
}

/** Rows in one rounded block: big corners outside, small ones between, a 2 dp gap. */
@Composable
private fun Group(p: Palette, header: String?, items: List<Item>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                header,
                color = p.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 8.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { i, item ->
                val big = 22.dp
                val small = 6.dp
                val shape = when {
                    items.size == 1 -> RoundedCornerShape(big)
                    i == 0 -> RoundedCornerShape(big, big, small, small)
                    i == items.lastIndex -> RoundedCornerShape(small, small, big, big)
                    else -> RoundedCornerShape(small)
                }
                Box(Modifier.fillMaxWidth().clip(shape).background(p.card)) { ItemRow(p, item) }
            }
        }
    }
}

@Composable
private fun TopTitle(p: Palette, title: String, back: Boolean, action: ImageVector? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (back) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = p.text)
                }
            }
            Spacer(Modifier.weight(1f))
            if (action != null) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(p.card),
                    contentAlignment = Alignment.Center
                ) { Icon(action, contentDescription = null, tint = p.text, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            title,
            color = p.text,
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 8.dp)
        )
    }
}

// ---------------------------------------------------------------- 1. Home

private data class HomeText(
    val settings: String, val about: String,
    val quick: List<String>,
    val account: Pair<String, String>, val privacy: Pair<String, String>, val stealth: Pair<String, String>,
    val chats: Pair<String, String>, val home: Pair<String, String>, val notifications: Pair<String, String>,
    val calls: Pair<String, String>, val storage: Pair<String, String>,
    val language: Pair<String, String>, val help: Pair<String, String>, val updates: Pair<String, String>,
    val version: String
)

private val EN = HomeText(
    settings = "Settings", about = "Building something new",
    quick = listOf("Starred", "History", "Vault", "Stickers"),
    account = "Account" to "2 accounts · linked devices",
    privacy = "Privacy" to "Last seen: Nobody · App lock on",
    stealth = "Stealth" to "Read receipts off · Anti-delete on",
    chats = "Chats" to "Dark · follows phone",
    home = "Home screen" to "Chats, Updates, Calls",
    notifications = "Notifications" to "Sound and vibrate",
    calls = "Calls" to "In-app calls · full screen",
    storage = "Storage and data" to "2.4 GB used",
    language = "App language" to "English",
    help = "Help and feedback" to "Report a bug, logs, community",
    updates = "App updates" to "Update available · 1.1.3-pre.3",
    version = "Wupp 1.1.3-pre.2"
)

private val AR = HomeText(
    settings = "الإعدادات", about = "أبني شيئًا جديدًا",
    quick = listOf("المميزة", "السجل", "الخزنة", "الملصقات"),
    account = "الحساب" to "حسابان · الأجهزة المرتبطة",
    privacy = "الخصوصية" to "آخر ظهور: لا أحد · قفل التطبيق مفعّل",
    stealth = "التخفي" to "إيصالات القراءة متوقفة · منع الحذف مفعّل",
    chats = "الدردشات" to "داكن · يتبع الهاتف",
    home = "الشاشة الرئيسية" to "الدردشات، التحديثات، المكالمات",
    notifications = "الإشعارات" to "الصوت والاهتزاز",
    calls = "المكالمات" to "مكالمات داخل التطبيق · ملء الشاشة",
    storage = "التخزين والبيانات" to "2.4 غيغابايت مستخدمة",
    language = "لغة التطبيق" to "العربية",
    help = "المساعدة والملاحظات" to "الإبلاغ عن خطأ، السجلات، المجتمع",
    updates = "تحديثات التطبيق" to "يتوفر تحديث · 1.1.3-pre.3",
    version = "Wupp 1.1.3-pre.2"
)

@Composable
private fun HomePage(p: Palette, t: HomeText) {
    Column(Modifier.fillMaxSize()) {
        TopTitle(p, t.settings, back = false, action = Icons.Outlined.Search)

        // Profile: photo, name, about, and your QR code one tap away.
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(60.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) { Text("AR", color = p.accent, fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Alex Rivera", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(t.about, color = p.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(p.accentSoft),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp)) }
        }

        // Wupp's own places, one tap each.
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val icons = listOf(Icons.Outlined.StarOutline, Icons.Outlined.History, Icons.Outlined.Lock, Icons.Outlined.EmojiEmotions)
            icons.forEachIndexed { i, icon ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.card)
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, contentDescription = null, tint = p.accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(t.quick[i], color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Group(
            p, null, listOf(
                Item(Icons.Outlined.Person, t.account.first, t.account.second),
                Item(Icons.Outlined.Lock, t.privacy.first, t.privacy.second),
                Item(Icons.Outlined.VisibilityOff, t.stealth.first, t.stealth.second)
            )
        )
        Spacer(Modifier.height(12.dp))
        Group(
            p, null, listOf(
                Item(Icons.Outlined.ChatBubbleOutline, t.chats.first, t.chats.second),
                Item(Icons.Outlined.Home, t.home.first, t.home.second),
                Item(Icons.Outlined.Notifications, t.notifications.first, t.notifications.second),
                Item(Icons.Outlined.Call, t.calls.first, t.calls.second),
                Item(Icons.Outlined.DataUsage, t.storage.first, t.storage.second)
            )
        )
        Spacer(Modifier.height(12.dp))
        Group(
            p, null, listOf(
                Item(Icons.Outlined.Language, t.language.first, t.language.second),
                Item(Icons.AutoMirrored.Outlined.HelpOutline, t.help.first, t.help.second),
                Item(Icons.Outlined.SystemUpdate, t.updates.first, t.updates.second, dot = true)
            )
        )
        Text(
            t.version,
            color = p.sub,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp)
        )
    }
}

// ---------------------------------------------------------------- 2. Stealth

@Composable
private fun StealthPage(p: Palette) {
    Column(Modifier.fillMaxSize()) {
        TopTitle(p, "Stealth", back = true)

        // The one big switch gets its own card at the top.
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.accentSoft)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(p.accent),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Offline mode", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("Off · messages sync live", color = p.sub, fontSize = 14.sp)
            }
            Switch(
                checked = false,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = p.card,
                    uncheckedBorderColor = Color.Transparent,
                    uncheckedThumbColor = p.sub
                )
            )
        }

        Group(
            p, "What others see", listOf(
                Item(Icons.Outlined.Timer, "Ghost mode", "Last seen and online frozen", toggle = true),
                Item(Icons.Outlined.DoneAll, "Read receipts", "Off", toggle = false),
                Item(Icons.Outlined.DoneAll, "Blue ticks after you reply", "On", toggle = true),
                Item(Icons.Outlined.Mic, "Played receipts", "Off", toggle = false),
                Item(Icons.Outlined.Keyboard, "Typing and recording", "Hidden", toggle = false),
                Item(Icons.Outlined.AccountCircle, "Ghost profiles", "2 profiles")
            )
        )
        Group(
            p, "What Wupp keeps", listOf(
                Item(Icons.Outlined.DeleteOutline, "Deleted messages", "Messages and statuses", toggle = true),
                Item(Icons.Outlined.PhotoLibrary, "View once", "Saved to your vault", toggle = true),
                Item(Icons.Outlined.Schedule, "Disappearing messages", "Kept after the timer", toggle = true),
                Item(Icons.Outlined.History, "Message history", "128 saved")
            )
        )
        Group(
            p, "On this screen", listOf(
                Item(Icons.Outlined.VisibilityOff, "Hide names", "Off", toggle = false),
                Item(Icons.Outlined.VisibilityOff, "Hide profile photos", "Off", toggle = false)
            )
        )
        Row(Modifier.padding(start = 28.dp, end = 28.dp, top = 14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = p.sub, modifier = Modifier.size(16.dp).padding(top = 2.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "These only change what Wupp sends. WhatsApp on your phone works as before.",
                color = p.sub,
                fontSize = 13.sp
            )
        }
    }
}

// ---------------------------------------------------------------- 3. Chats

@Composable
private fun ChatsPage(p: Palette) {
    val wa = LocalWaColors.current
    Column(Modifier.fillMaxSize()) {
        TopTitle(p, "Chats", back = true)

        // Theme: a live preview, then the choices right under it.
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(p.card)
                .padding(12.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(wa.chatCanvas)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Bubble("Are we still on for tonight?", "7:58 PM", wa.incomingBubble, wa.textPrimary, start = true)
                Bubble("Yes, 8 pm. See you there", "7:59 PM", wa.outgoingBubble, wa.textPrimary, start = false)
            }
            Text(
                "Theme",
                color = p.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Follow phone", "Light", "Dark", "More").forEachIndexed { i, label ->
                    val on = i == 0
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) p.accent else Color.Transparent)
                            .border(1.dp, if (on) p.accent else p.divider, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(label, color = if (on) Color.White else p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Text(
                "Accent",
                color = p.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 10.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)) {
                listOf(p.accent, Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFFF59E0B), Color(0xFF64748B)).forEachIndexed { i, c ->
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c)
                            .then(if (i == 0) Modifier.border(3.dp, p.card, CircleShape) else Modifier)
                    )
                }
            }
        }

        Group(
            p, "Display", listOf(
                Item(Icons.Outlined.Wallpaper, "Wallpaper", "Doodle"),
                Item(Icons.Outlined.TextFields, "Font size", "Medium"),
                Item(Icons.Outlined.EmojiEmotions, "Emoji style", "System")
            )
        )
        Group(
            p, "Writing", listOf(
                Item(Icons.AutoMirrored.Outlined.KeyboardReturn, "Enter sends", "Off", toggle = false),
                Item(Icons.Outlined.Keyboard, "Message box layout", "Attach on the left"),
                Item(Icons.Outlined.EmojiEmotions, "Quick reactions", "👍  ❤️  😂  😮  😢  🙏")
            )
        )
        Group(
            p, "Time", listOf(
                Item(Icons.Outlined.Schedule, "Time format", "12-hour"),
                Item(Icons.Outlined.Timer, "Show seconds", "Off", toggle = false)
            )
        )
    }
}

@Composable
private fun Bubble(text: String, time: String, bg: Color, fg: Color, start: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd) {
        Row(
            Modifier
                .widthIn(max = 260.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(text, color = fg, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            Text(time, color = fg.copy(alpha = 0.6f), fontSize = 11.sp)
        }
    }
}

// ---------------------------------------------------------------- 4. Search

@Composable
private fun SearchPage(p: Palette) {
    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        Row(
            Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(p.card)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = p.text)
            }
            Spacer(Modifier.width(4.dp))
            Text("read", color = p.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = p.sub)
            }
        }
        Group(
            p, "Stealth", listOf(
                Item(Icons.Outlined.DoneAll, "Read receipts", "Off", toggle = false),
                Item(Icons.Outlined.DoneAll, "Blue ticks after you reply", "On", toggle = true)
            )
        )
        Group(
            p, "Notifications", listOf(
                Item(Icons.Outlined.Notifications, "Read popup", "Only when the screen is off")
            )
        )
        Group(
            p, "Chats", listOf(
                Item(Icons.Outlined.TextFields, "Read more on long messages", "On", toggle = true)
            )
        )
    }
}
