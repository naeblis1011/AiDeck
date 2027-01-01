# AI Deck (Hybrid Android Multi-AI Workspace)

Lightweight, local-first Android app (Kotlin + Jetpack Compose) combining isolated multi-account WebView containers with a native multi-provider API engine.

## Features
- **Web Hub (Isolated Containers):** Separate cookies, localStorage, and sessions per account via AndroidX WebKit `ProfileStore` (`WebViewCompat.setProfile`). Includes presets for Muse, ChatGPT, Gemini, Claude, DeepSeek, Grok, Perplexity, and custom URLs.
- **Broadcast & Compare:** Send one prompt to multiple API accounts in parallel and compare outputs + latency.
- **Group Chat + Manager AI:** Run multi-AI discussions where a Manager AI plans the approach, specialist AIs reply in sequence (with `@AccountName` targeting), and the Manager synthesizes one final verdict.
- **Local Security:** Hardware-backed Android Keystore (`AES-256-GCM`) vault, salted `PBKDF2-SHA256` local PIN lock with auto-lock on background, and passphrase-encrypted `.aideck` local backups.
- **Per-Account Proxies:** HTTP/HTTPS/SOCKS5 proxy settings per account (independent `OkHttpClient` per API account; active-session `ProxyController` switching on WebView).

## Build APK Without Android Studio (GitHub Actions)
1. Create a new private or public repository on GitHub.
2. Unzip `aideck-android.zip` and upload all files inside `aideck-android/` to the repository root (make sure `.github/workflows/build-apk.yml` is included).
3. Open the **Actions** tab → click **Build Android APK** → wait ~2–3 minutes.
4. Download **AIDeck-Android-APK** from Artifacts, unzip it, and install `app-debug.apk` on your Android phone.

## Known Android Platform Limits
- **Google Sign-In inside WebViews:** Google blocks OAuth inside embedded WebViews (`disallowed_useragent`). Use email/password login for web accounts where available, or API keys for Gemini.
- **WebView Proxy Scope:** Android WebView's `ProxyController` is process-wide, so switching WebView accounts applies that account's proxy globally for the active session. API accounts use true simultaneous per-account OkHttp proxies.
