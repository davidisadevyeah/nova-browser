# NOVA Browser

A lightweight native Android browser written in Kotlin and powered by Android WebView.

## Features
- URL entry and web search
- Back, forward, reload and home
- Multiple in-memory tabs
- Persistent bookmarks and browsing history
- DownloadManager integration
- Dark/light control theme toggle
- Clear history, cookies and cached site data
- Safe scheme handling for HTTP(S), mailto and tel links

## Build
1. Open this folder in Android Studio (recent version).
2. Allow Gradle sync.
3. Install Android SDK Platform 36 and Android SDK Build-Tools.
4. Run the `app` configuration on a device, or use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

The APK is normally produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Compatibility
- `minSdk 23` (Android 6.0)
- `targetSdk 36`
- Runs on newer Android releases, including Android 17, subject to platform WebView availability.

## Security notes
- JavaScript and DOM storage are enabled because modern sites require them.
- File/content access from WebView is disabled.
- Only HTTPS/HTTP pages are loaded in the embedded browser.
- Downloads use Android DownloadManager.
- This is a starter browser, not a hardened privacy browser. It does not include private browsing, ad blocking, sync, password storage, or a download permission manager.
