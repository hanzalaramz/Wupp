<div align="center">

<br/>

<img src="app/src/main/res/drawable/wupp_logo.png" alt="Wupp app icon" width="112" />

# Wupp: Android companion app for WhatsApp

**Free, ad-free Android client that links to your WhatsApp account as a second device. Ghost mode, hidden read receipts, kept deleted messages, an AMOLED design and in-app calls.**

<br/>

[![Latest Release](https://img.shields.io/github/v/release/hanzalaramz/Wupp?style=for-the-badge&labelColor=0d1117&color=2BC46D)](https://github.com/hanzalaramz/Wupp/releases/latest)
[![Pre-release](https://img.shields.io/github/v/release/hanzalaramz/Wupp?include_prereleases&label=pre-release&style=for-the-badge&labelColor=0d1117&color=d29922)](https://github.com/hanzalaramz/Wupp/releases)
[![Downloads](https://img.shields.io/github/downloads/hanzalaramz/Wupp/total?style=for-the-badge&labelColor=0d1117&color=1f6feb)](https://github.com/hanzalaramz/Wupp/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/hanzalaramz/Wupp/ci.yml?branch=main&label=CI&style=for-the-badge&labelColor=0d1117)](https://github.com/hanzalaramz/Wupp/actions/workflows/ci.yml)
<br/>
[![Telegram](https://img.shields.io/badge/Telegram-Join%20Community-26A5E4?style=for-the-badge&labelColor=0d1117&logo=telegram&logoColor=white)](https://t.me/+Y_63UGK8tgxjMjE0)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&labelColor=0d1117)](https://github.com/hanzalaramz/Wupp/releases/latest)
[![License: PolyForm Strict](https://img.shields.io/badge/License-PolyForm_Strict_1.0-8957e5?style=for-the-badge&labelColor=0d1117)](LICENSE)

<br/>

[**Website**](https://wupp-app.vercel.app) · [**Download**](#download) · [**Screenshots**](#screenshots) · [**Features**](#features) · [**FAQ**](#faq) · [**Build**](#for-developers) · [**Community**](https://t.me/+Y_63UGK8tgxjMjE0)

</div>

## What is Wupp?

Wupp is a free Android app that connects to your existing WhatsApp account as a linked companion device, the same way WhatsApp Web does. You keep the official app on your phone, and Wupp adds privacy controls (ghost mode, hidden blue ticks, hidden typing, kept deleted and edited messages), a customizable AMOLED interface and encrypted in-app voice and video calls. It runs on Android 8.0 and newer, has no ads or tracking, and is built on the open-source [`whatsapp-rust`](https://github.com/oxidezap/whatsapp-rust) engine. Its source code is public to read under the PolyForm Strict License. Wupp is an independent project, not made by WhatsApp or Meta.

> [!IMPORTANT]
> **Keep official WhatsApp installed.**
> Wupp links to your account as a companion device, like WhatsApp Web. It doesn't replace the official app: you still need it on your phone to verify your account, start chats with new numbers, and keep the linked session alive (it expires after 14 days without your phone).

---

<div align="center">

<h2><a id="screenshots"></a>Screenshots</h2>

<b>Chats</b>

<img src="assets/screenshots/chats_dark.png" alt="Wupp chat list in the AMOLED dark theme" width="24%" />
<img src="assets/screenshots/chat_dark.png" alt="A chat showing an edited message, a kept deleted message, a reply and a reaction" width="24%" />
<img src="assets/screenshots/chats_light.png" alt="Chat list in the light theme" width="24%" />
<img src="assets/screenshots/chat_light.png" alt="A chat in the light theme" width="24%" />

<br/><br/>

<b>Settings</b>

<img src="assets/screenshots/settings_privacy.png" alt="Wupp privacy settings: ghost mode, hidden read receipts and anti-delete" width="24%" />
<img src="assets/screenshots/settings_calls.png" alt="Call settings" width="24%" />
<img src="assets/screenshots/settings_appearance.png" alt="Appearance settings with sticker size, emoji style and message bar options" width="24%" />
<img src="assets/screenshots/settings_updates.png" alt="Updates, backup and GitHub support settings" width="24%" />

<sub>Every screenshot is drawn from the app's own UI code with made-up people, so no real account appears (see <a href="#screenshots-for-developers">how they're made</a>).</sub>

</div>

---

## <a id="features"></a>Features

<table>
<tr>
<td width="50%" valign="top">

### 🕶️ Privacy
- **Ghost mode:** freeze your last seen and stay hidden while online.
- **Hide ticks and typing:** turn off read ticks, played ticks for voice notes, and "typing…" globally or per chat.
- **Keep deleted messages:** deleted messages, statuses and edit history stay on your phone.
- **App and chat lock:** lock the app or single chats with fingerprint, face or PIN, and hide names and photos inside chats.
- **Hide the Forwarded label:** forward a message as if it were new, if you want.

</td>
<td width="50%" valign="top">

### 📞 Calls & media
- **In-app voice and video calls:** encrypted calls inside Wupp, with a movable self-view, a full call screen on the lock screen, and a tile for each person in group video calls.
- **Photos and voice notes:** send up to 10 photos or videos at once with captions, pause and resume voice notes, and transcribe audio on the phone.
- **Status:** post a text, photo or video status straight from Wupp, and watch video statuses play on their cards.
- **Storage control:** free space by deleting downloaded media for one chat or all of them. The messages stay, so you can download again.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 🎨 Look & feel
- **AMOLED and glass UI:** pure black by default, with translucent bars and menus.
- **Your layout:** Classic, iOS-style or Compact home, custom colors, wallpaper for chats and Home, and hide the tabs you don't use.
- **Chat options:** bubble styles and tails, text and sticker size, and where the camera and attach buttons sit in the message bar.
- **Emoji style:** keep your phone's emoji, switch to Noto Color Emoji or OpenMoji, or import an emoji font you own.
- **Stickers:** make your own in Sticker Studio and keep favorites on the phone.

</td>
<td width="50%" valign="top">

### 🧰 Handy extras
- **Groups:** `@` mention suggestions, `@everyone`, member cards, admin-only groups, and folded replies under announcements.
- **Messages:** schedule a message by long-pressing Send, keep a draft per chat, select part of a long message to copy, and forward photos and files instantly with the "Forwarded" label.
- **Business chats:** messages with buttons from banks, shops and deliveries show up, and the buttons work.
- **Contacts and sharing:** edit a contact from its info page, send locations and contact cards, and scan or share QR codes.
- **Accounts and updates:** switch between accounts and install signed updates inside the app.

</td>
</tr>
</table>

Wupp is available in **English, Arabic, Spanish, French, Italian and Turkish**, with full right-to-left support for Arabic.

---

<div align="center">

<h2><a id="download"></a>Download</h2>

[![Download Latest APK](https://img.shields.io/badge/Download_APK-GitHub_Releases-2BC46D?style=for-the-badge&logo=github&logoColor=white)](https://github.com/hanzalaramz/Wupp/releases/latest)
&nbsp;
[![Track with Obtainium](https://img.shields.io/badge/Get_Updates-Obtainium-6750A4?style=for-the-badge&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/hanzalaramz/Wupp)

<sub>Pick <code>arm64-v8a</code> for most phones from the last few years, or <code>universal</code> for older 32-bit or x86 devices.</sub>

</div>

1. Keep official WhatsApp installed and logged in on your phone.
2. Install the latest APK from [Releases](https://github.com/hanzalaramz/Wupp/releases/latest) (Android 8.0 or newer).
3. Allow the setup permissions, then in official WhatsApp open **Linked devices** and link Wupp with the QR code or a phone-number code.

New versions show up inside Wupp and install over the old one, without logging you out. To try new things early, turn on **Receive Pre-release Updates** in **Settings › Updates & GitHub Support**.

---

## Privacy & safety

Wupp has **no ads, no analytics and no tracking**. Your chats, media and keys stay on your phone.

- Messages, calls and media go straight between your phone and WhatsApp's servers, through the open-source [`whatsapp-rust`](https://github.com/oxidezap/whatsapp-rust) engine.
- Cooldowns, rate-limit backoff, a warning before messaging a brand-new number, and a 14-day reminder help keep your linked session healthy. [ARCHITECTURE.md](ARCHITECTURE.md) has the technical details.
- Wupp only contacts GitHub to check for updates, or when you choose to send a bug report.

> [!WARNING]
> Wupp is an unofficial client. Using it may go against WhatsApp's Terms of Service, and accounts using unofficial clients can be restricted. The safeguards lower that risk but can't remove it.

---

## <a id="faq"></a>FAQ

<details>
<summary><b>Is Wupp free?</b></summary>
<br/>
Yes. Wupp is free to download and use, with no ads, no subscriptions and no tracking. Its source code is public to read under the PolyForm Strict License, which doesn't allow copying, changing or republishing it.
</details>

<details>
<summary><b>How is Wupp different from WhatsApp Web?</b></summary>
<br/>
Both link to your account as a companion device. Wupp is a native Android app instead of a browser page, so it adds things WhatsApp Web doesn't have on a phone: ghost mode, hidden read and played receipts, kept deleted messages and edit history, in-app calls, chat locks and a fully customizable look.
</details>

<details>
<summary><b>Does Wupp need root, Xposed or a modded WhatsApp?</b></summary>
<br/>
No. Wupp is a normal app you install from an APK. It doesn't patch or modify the official WhatsApp app, and it doesn't need root, Xposed or LSPosed.
</details>

<details>
<summary><b>Can I read messages without sending blue ticks?</b></summary>
<br/>
Yes. Turn on <b>Hide read receipts</b> in <b>Settings › Privacy</b>, for all chats or per chat. "Blue ticks after reply" sends them only once you answer. Played ticks for voice notes and the "typing…" indicator can be hidden the same way.
</details>

<details>
<summary><b>Can I see deleted messages?</b></summary>
<br/>
Yes, for messages that reached Wupp before they were deleted. With <b>Anti-delete</b> on, deleted messages and statuses stay on your phone with a small mark, and edited messages keep their earlier versions in Message history.
</details>

<details>
<summary><b>Does Wupp work on Android 8, 9 or 10?</b></summary>
<br/>
Wupp needs Android 8.0 (Oreo) or newer. Pick the <code>arm64-v8a</code> APK for most phones, or <code>universal</code> for older 32-bit or x86 devices.
</details>

<details>
<summary><b>Can my WhatsApp account get banned for using Wupp?</b></summary>
<br/>
It's possible. Wupp is an unofficial client, and WhatsApp can restrict accounts that use one. Wupp spaces out what it sends, backs off when WhatsApp asks it to, and warns you before messaging a new number, which lowers the risk but can't remove it.
</details>

<details>
<summary><b>Can I uninstall official WhatsApp after linking?</b></summary>
<br/>
No. Keep it installed so your account stays verified and the linked session doesn't expire.
</details>

<details>
<summary><b>Why does Wupp warn me before messaging a new number?</b></summary>
<br/>
A first message to a number you've never chatted with, sent from a linked device, can hit WhatsApp's "Error 463" check. Starting those chats from official WhatsApp is safer. After that, carry on in Wupp.
</details>

<details>
<summary><b>Google Play Protect warns about Wupp. Is it safe?</b></summary>
<br/>
Play Protect warns about many apps installed from outside the Play Store, mostly because few people have installed that exact APK. Tap <b>Scan app</b>, or <b>More details › Install anyway</b>. Every release is signed with the same key, and you can check the APK against <code>SHA256SUMS.txt</code> on the release page.
</details>

<details>
<summary><b>Where do I report a bug or suggest an idea?</b></summary>
<br/>
In Wupp, open <b>Settings › Updates &amp; GitHub Support</b> or the top-right menu › <b>Report bug / Feedback</b>. You can also open a <a href="https://github.com/hanzalaramz/Wupp/issues">GitHub issue</a>, post in <a href="https://github.com/hanzalaramz/Wupp/discussions">Discussions</a>, or ask in the <a href="https://t.me/+Y_63UGK8tgxjMjE0">Telegram group</a>.
</details>

---

## <a id="for-developers"></a>For developers

| Part | What it is |
| --- | --- |
| `app/` | Android app in Kotlin + Jetpack Compose (Material 3). Package `com.wupp.app`, `minSdk 26`, `targetSdk 36`. |
| `rustbridge/` | Rust JNI bridge on top of [`whatsapp-rust`](https://github.com/oxidezap/whatsapp-rust) (pinned in `rustbridge/Cargo.toml`). |

<details>
<summary><b>Build from source</b></summary>
<br/>

You need Rust with the `aarch64-linux-android` target, JDK 21, Gradle 9.6.1+, and the Android SDK with NDK 27.

```bash
bash rustbridge/build-android.sh   # Windows: .\rustbridge\build-android.ps1
gradle assembleDebug
```

Run the unit and screenshot tests the same way CI does:

```bash
gradle testDebugUnitTest
```

</details>

<details>
<summary><b><a id="screenshots-for-developers"></a>Refresh the README screenshots</b></summary>
<br/>

The screenshots are drawn by [Roborazzi](https://github.com/takahirom/roborazzi) from Wupp's real chat rows, bubbles, bars and setting rows, filled with made-up people, so no real account ever ends up in the repo.

```bash
gradle :app:testDebugUnitTest --tests "*ReadmeShowcaseScreenshotTest" --tests "*ReadmeSettingsScreenshotTest" -Proborazzi.record=true
```

The images land in `app/build/outputs/roborazzi/readme_*.png`. Copy them to `assets/screenshots/` (the README uses 720 px wide copies).

</details>

Before opening a pull request, read [CONTRIBUTING.md](CONTRIBUTING.md). Release notes live in [CHANGELOG.md](CHANGELOG.md), and security reports go through [SECURITY.md](SECURITY.md).

---

## Official source and forks

The only official Wupp is the one in this repository, [`hanzalaramz/Wupp`](https://github.com/hanzalaramz/Wupp), with releases on its [Releases page](https://github.com/hanzalaramz/Wupp/releases) and the website [wupp-app.vercel.app](https://wupp-app.vercel.app). Official APKs are signed with the same key every time, and each release lists their checksums in `SHA256SUMS.txt`.

Since December 7, 2026, Wupp is under the [PolyForm Strict License 1.0.0](LICENSE). You can read the code and build it for your own use, but you may not change it, copy it into another project, or publish an app made from it, under any name. The Wupp name and logo aren't licensed to anyone.

Copies of Wupp's code published after that date, rebranded or not, break the license and will be reported to GitHub and app stores. Versions from before the change stay under the MIT License; see [NOTICE.md](NOTICE.md).

If you spot an app that copies Wupp, please [open an issue](https://github.com/hanzalaramz/Wupp/issues) with a link to it.

## Disclaimer

Wupp is an independent project. It isn't affiliated with, endorsed by or connected to WhatsApp LLC or Meta Platforms, Inc. "WhatsApp" is a trademark of its owner and is used here only to describe what Wupp works with. Use Wupp at your own risk.

## Credits & license

Built with [whatsapp-rust](https://github.com/oxidezap/whatsapp-rust), Jetpack Compose, Material 3, Room, Media3, CameraX and Coil, and tested with Robolectric and Roborazzi. Licensed under the [PolyForm Strict License 1.0.0](LICENSE); earlier versions and third-party notices are in [NOTICE.md](NOTICE.md).

- The call sound `fbi_1` (`app/src/main/res/raw/call_emoji_fbi.wav`) is used under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) (`attribution_4`). The other call sounds (`buzzer`, `cry`, `fart`, `meow`, `rimshot`) are CC0 / public domain.
