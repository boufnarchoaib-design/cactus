# Cactus

A small Android browser. It uses the WebView that is already on your phone, so the download is about 4 MB.

**[Website](https://ch-b-dev.github.io/cactus/)** · **[Download](https://github.com/ch-b-dev/cactus/releases/latest)** · **[Cactus for Windows](https://github.com/ch-b-dev/cactus-desktop)**

<p>
  <img src="docs/img/home.jpg" width="24%" alt="Home page with a search box, shortcuts and a wallpaper">
  <img src="docs/img/page.jpg" width="24%" alt="A web page with floating glass bars">
  <img src="docs/img/tabs.jpg" width="24%" alt="Open tabs as pictures">
  <img src="docs/img/light.jpg" width="24%" alt="Home page in light mode">
</p>

It has:

- **Address bar** that searches or opens addresses, with suggestions from your history and bookmarks. The search engine you chose suggests searches too: it gets what you type, except in private tabs. This can be switched off.
- **Tabs** that come back after a restart, with their back list. Only the current tab and up to two others stay in memory.
- **Ad and tracker blocking** with EasyList and EasyPrivacy, a counter for each page, and a switch for each site. It also stops pop-up tabs from known ad sites, and hides the empty spaces that ads leave. The lists update weekly.
- **Bookmarks, history and downloads**. A bubble with a wavy ring shows how far a download is, and so does a wavy line in the list. Files that a page makes itself (`blob:` and `data:`) can be saved too. A download whose connection broke goes on or starts again by itself, and failed ones have a button to try again.
- **Camera, microphone and location** for sites that ask, after you allow it. Cactus can remember your choice for a site, except in private tabs.
- **Import and export of bookmarks**: reads the HTML file of other browsers and the ZIP file of Google Takeout
- **Private tabs** with their own cookies, which are deleted when the last one is closed
- **Tab groups** with a name and a color
- **Lock for private tabs** with the fingerprint or screen lock of the phone (Android 10 and later)
- **Find in page**, **desktop site** and **save as PDF** in the menu
- **Text size** and **dark pages**, for reading at night
- **Voice search** through the speech app of the phone
- **Home page** with a search box, your own shortcuts with the logos of the sites and a choice of wallpapers
- **Undo** when you close a tab by accident, and buttons to copy, paste and share addresses
- **Choice of search engine:** DuckDuckGo, Google, Bing, Brave Search or Ecosia
- **Home, Search and You** in one floating bar that shrinks into a round search button while you scroll, with downloads and tabs at the top. Home and Tabs show your open tabs as pictures, which are never saved. Swipe sideways on the bars to switch between tabs.
- **Glass look:** floating bars and a menu that blur the page behind them, hide while you scroll down, and move with springs. Android 13 and later also bend the page at the edges, Android 12 only blurs, and older phones get a plain translucent look. It can be switched off.
- **Updates from inside the app** since version 0.4.0: **Settings > Check for updates**
- **Light and dark mode**, following the phone or as you choose
- **App color** of your choice for buttons, icons and bars

Requires Android 9 or later.

## Install

Download the APK from the [latest release](https://github.com/ch-b-dev/cactus/releases/latest) and open it on your phone. Android may ask you to allow installs from your browser first.

## What it can't do

Some things aren't possible, or not reliable, in a browser based on WebView:

- Extensions, sync and web push notifications
- Signing in with Google on many sites, because Google blocks WebView
- Blocking every ad. YouTube ads often get through, some new pop-ups and ad spaces aren't on the lists yet, and WebView doesn't say what kind of file a page asks for, so some rules are applied by a best guess.

On pages that scroll inside a part of the page, the bars stay in place, because WebView doesn't report that scrolling.

Saving files that a page makes itself needs a recent version of Android System WebView. Pages with an invalid certificate can't be opened.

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
| `engine` | WebView, tabs, downloads, and the `RequestFilter` interface |
| `adblock` | Filter lists, their updates, and the rule matcher |
| `glass` | The glass look: blur, lens effect and springs |
| `data` | Bookmarks, history and open tabs (Room), settings (DataStore) |

`scripts/update-lists.sh` refreshes the filter lists that come with the app.

## Filter lists

EasyList and EasyPrivacy are made by the [EasyList authors](https://easylist.to/) and used under the [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/) licence. The copies in this project are shortened: comments and rules that Cactus can't use were removed.

## Author

Made by [ch-b_dev](https://github.com/ch-b-dev).
