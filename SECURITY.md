# Security policy

How to report security problems in [Wupp](README.md), the open-source Android companion app for WhatsApp, and how it keeps your data on your phone.

## Reporting a vulnerability

Do not file security bugs, credential leaks, or session-handling vulnerabilities as public GitHub issues. Report them privately through GitHub's Security tab if Private Vulnerability Reporting is enabled on this repository, or contact the maintainer directly with reproduction steps and the affected Wupp version.

## Handling local data

Wupp stores WhatsApp companion session keys, contacts, and downloaded media on the device. Never upload databases, session files, or signing keystores to issues or pull requests. Releases built by `.github/workflows/release.yml` include `SHA256SUMS.txt` so users can check downloaded APKs.

## Google Play Protect warnings

Play Protect judges every APK installed from outside the Play Store. Some causes we fix in code, the rest only Google can clear.

What the app already does:

- `targetSdk` stays within two Android versions of the newest one. Further behind than that, Play Protect shows "This app was built for an older version of Android" on every new phone. Raise it each year when a new Android version ships.
- No SMS, notification-listener or accessibility permissions. Play Protect blocks sideloaded apps that ask for those outright.
- The in-app updater installs only Wupp itself (`setAppPackageName`), and a Play Protect block shows clear steps instead of an error code.
- Every release is signed with the same key. Never change the signing key or the `com.wupp.app` package name. Play Protect's trust is tied to both.

What the maintainer has to do (once per key/package, outside the code):

1. **Register with Android developer verification** in the [Android Developer Console](https://developer.android.com/developer-verification/guides): verify your identity and register `com.wupp.app` with the release signing key. Certified Android devices are starting to require this for apps installed from outside Play (some countries from September 2026, everywhere from 2027).
2. **If a release is flagged "Harmful app blocked", file a [Play Protect appeal](https://support.google.com/googleplay/android-developer/contact/protectappeals)** with the APK's SHA-256 from `SHA256SUMS.txt`. Google doesn't reply, so check the next release to see if the flag is gone. See Google's [warning guide](https://developers.google.com/android/play-protect/warning-dev-guidance) for what each warning means.

"App scan recommended" and "Send app for security check" can't be appealed. They clear once enough people scan the app.
