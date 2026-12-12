# Supernova Launcher 📱

#### Infinitely Customizable Android Homescreen.

All the features you love from other launchers, without the things you hate. No ads. No tracking. Free and open source.

You can import your settings from Lawnchair, Nova or Smart Launcher to get started quickly.

### Additions in This Fork
Built on top of upstream [tanujnotes/Supernova](https://github.com/tanujnotes/Supernova) (`v0.3.5`):

* **Home-screen Unlock Animation** (*Home screen → Animations → Unlock animation*): Material spring fly-out for icons and widgets radiating from screen center, paired with slide-in dock and search bar, plus lockscreen-aware fade-in from black (skipped automatically when the wallpaper is already visible on the lockscreen).
* **Per-Icon Glass Blur & Flat Border Toggle** (*Icons & labels → Glass background*): Independent live background blur slider for icon tiles (clipped to the active icon shape) and a **Glass border** toggle to switch between shaded rim and flat glass.
* **Custom Color for Themed Icons** (*Icons & labels → Themed icons → Custom color*): Override the system Material You palette with any custom color (with inline color swatch + toggle), including launcher action tiles such as the dock's app drawer button.
* **Home Search Bar Enhancements** (*Home screen → Search bar*):
  * **Open Google search on tap**: Tap the desktop search bar to jump straight into Google Search (Nova-style) while keeping app search in the app drawer.
  * **Background blur**: Independent flat live blur behind the desktop search bar.
* **Smooth Full-Screen Folder Blur & Scrim**: Folder open/close transitions animate both the background dimming scrim and a single-pass full-screen live blur 1:1 with the folder reveal animation (with flicker-free close on One UI).
* **GestureNavContract Return-to-Icon Support**: Implements Android's `gesture_nav_contract_v1` return-to-icon animation handshake for home gestures on supporting launchers/ROMs.
* All new preferences are included in Supernova's backup export/import.

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png"
    alt="Get it on F-Droid"
    height="80" align="middle">](https://f-droid.org/packages/com.supernova.launcher)

### Install
* [F-Droid](https://f-droid.org/packages/com.supernova.launcher)
* [Download APK](https://github.com/tanujnotes/Supernova/releases)
* Play Store: Currently under testing. Releasing this month.

### Translate
* Help translate Supernova: see [TRANSLATING.md](TRANSLATING.md).

### Follow
* X/Twitter [@SupernovaLaunch](https://x.com/supernovalaunch)
* Telegram [Supernova](https://t.me/+-ornWySV8v5mODRl)

### License
* AGPL-3.0
* See [LICENSE](LICENSE).

### Developer
* X/Twitter [@tanujnotes](https://x.com/tanujnotes)
* Website [tanujnotes.com](https://tanujnotes.github.io)

##

Please ⭐️ if you can.

Thank you!

##

*P.S. Xiaomi doesn't allow navigation gestures with third-party launchers. To fix that, try our free and [open-source](https://github.com/tanujnotes/Ogesture) app called [Ogesture](https://play.google.com/store/apps/details?id=com.ogesture).*
