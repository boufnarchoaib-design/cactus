# Cactus

A small Android browser. It uses the WebView that is already on your phone, so the download is under 3 MB.

Cactus is being built in stages. This is stage 1, the basic browser:

- **Address bar** that searches or opens addresses, with suggestions from your history and bookmarks
- **Tabs** that come back after a restart, with their back list. Only the current tab and up to two others stay in memory.
- **Bookmarks, history and downloads**
- **Choice of search engine:** DuckDuckGo, Google, Bing, Brave Search or Ecosia
- **Light and dark mode**, following the phone

Next are ad and tracker blocking (stage 2) and a glass-like look (stage 3).

Requires Android 9 or later.

## What it can't do

Some things aren't possible, or not reliable, in a browser based on WebView:

- Extensions, sync and web push notifications
- Signing in with Google on many sites, because Google blocks WebView
- Saving files that a page creates itself (`blob:` and `data:` downloads)

Pages can't use the camera, microphone or location. Pages with an invalid certificate can't be opened.

## Build

You need JDK 17 or later and the Android SDK with platform 37.2. Android Studio can install both.

```
git clone https://github.com/ch-b-dev/cactus.git
cd cactus
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. Run the tests and lint with:

```
./gradlew testDebugUnitTest lintDebug
```

To sign a release build, create `AndroidKeys/cactus/keystore.properties` in your home folder. The keys it needs are listed in `app/build.gradle.kts`.

## Code

| Module | Contents |
| --- | --- |
| `app` | Screens, and the code that connects the other modules |
| `engine` | WebView, tabs, downloads, and the `RequestFilter` interface for the ad blocker |
| `data` | Bookmarks, history and open tabs (Room), settings (DataStore) |
