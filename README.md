# Supernova Launcher 📱

#### Infinitely Customizable Android Homescreen.

All the features you love from other launchers, without the things you hate. No ads. No tracking. Free and open source.

You can import your settings from Lawnchair, Nova or Smart Launcher to get started quickly.

### Additions in This Fork
Built on top of upstream [tanujnotes/Supernova](https://github.com/tanujnotes/Supernova) (`v0.3.5`):

* **Home-screen Unlock Animation** (*Home screen → Animations → Unlock animation*): 8 Material spring animation styles (**Staggered from center**, **Staggered from fingerprint**, **Wave from bottom**, **Wave from top**, **Wave from center**, **Wave from fingerprint**, **Wave from outer**, **Wave from inner**) treating icons and widgets uniformly by position, paired with slide-in dock/search bar and a 5-second directional blurred wallpaper reveal mask (expanding/contracting circle or linear wipe matched to the style's origin, skipped automatically when the wallpaper is already visible on the lockscreen).
* **Per-Icon Glass Blur & Flat Border Toggle** (*Icons & labels → Glass background*): Independent live background blur slider for icon tiles (clipped to the active icon shape) and a **Glass border** toggle to switch between shaded rim and flat glass.
* **Custom Color for Themed Icons** (*Icons & labels → Themed icons → Custom color*): Override the system Material You palette with any custom color (with inline color swatch + toggle), including launcher action tiles such as the dock's app drawer button.
* **Home Search Bar Enhancements** (*Home screen → Search bar*):
  * **Open Google search on tap**: Tap the desktop search bar to jump straight into Google Search (Nova-style) while keeping app search in the app drawer.
  * **Background blur**: Independent flat live blur behind the desktop search bar.
* **Smooth Full-Screen Folder Blur & Scrim**: Folder open/close transitions animate both the background dimming scrim and a single-pass full-screen live blur 1:1 with the folder reveal animation (with flicker-free close on One UI).
* **Long-Press Menu Animations & Drop Shadow** (*Long-press menu*):
  * **Animate long-press menu** (**Spring** or **Slide** style): Material You spring bounce or slide entrance, rounded-corner top/bottom clip collapse onto tapped options, and inertia exit scaling toward the cancel-tap location — keeping live menu blur attached throughout.
  * **Drop shadow**: Independent toggle for rounded drop shadows under long-press and choice menus (including over live blur).
* **Updated Settings Previews**: Live previews in Settings reflect icon glass blur, popup blur & drop shadow, multi-row & pill-shaped dock, dock margin, and folder padding/margins.
* **GestureNavContract Return-to-Icon Support**: Implements Android's `gesture_nav_contract_v1` return-to-icon animation handshake for home gestures on supporting launchers/ROMs.
* All new preferences are included in Supernova's backup export/import.

#### Added from jwlei's Nebula Launcher
Integrated from [jwlei/nebula-launcher](https://github.com/jwlei/nebula-launcher) (adapted to use Supernova's native live hardware blur):

* **Live Popup & Choice Menu Blur** (*Long-press menu → Background blur*): Hardware-blurred long-press context menus and settings choice menus.
* **10 New Gesture & Shortcut Actions**: Flashlight, Take screenshot, Power menu, Open camera, Alarms, Play/pause, Next/Previous track, Volume panel, Locked apps, and Search by index.
* **External Launcher Action Intents & App Shortcuts**: Expose Supernova actions (`OPEN_SEARCH`, `OPEN_DRAWER`, `OPEN_FEED`, `EXPAND_NOTIFICATIONS`, `DEFAULT_PAGE`, `DESKTOP_PREVIEWS`) to Tasker, edge-gesture apps, and shortcut pickers.
* **Multi-Row & Floating Pill Dock** (*Dock*): Up to 3 dock rows, fully round pill shape, configurable floating margin, and negative padding support.
* **Folder Padding & Margins** (*Folders*): Independent horizontal/vertical icon padding (including negative values for tighter grids) and card margins.
* **Biometric Locked Apps**: Lock apps behind fingerprint/face/PIN, kept separate from hidden apps and accessible from the All tab's menu or via gesture.
* **A–Z Search by Index & Alphabet List Fast-Scroller** (*App drawer*): Jump straight to apps by first-letter tiles, or switch the drawer fast-scroller to an A–Z alphabet column on the left or right edge.
* **Built-in Widgets**: Live-blurred **Blur panel** widget (powered by `SamsungBlur`), plus **Clock** and **Calendar** widgets.
* **Settings Polish**: Long-press any changed setting row to reset it to default (with Undo), plus smoother consecutive drawer tab swipes.

### Install
I made this fork just so that I could add the features that I want to Supernova. You're welcome to download the APK, but I make no claims that it's been tested on anything other than my own hardware, and accept no responsibility for any issues that may arise from running it on yours.

* [Download APK](https://github.com/RufusIbiza/Supernova/releases)
* For official builds, see upstream [tanujnotes/Supernova](https://github.com/tanujnotes/Supernova/releases).

### Follow
* Bluesky [@yorkshire-monkey.bsky.social](https://bsky.app/profile/yorkshire-monkey.bsky.social)

### License
* AGPL-3.0
* See [LICENSE](LICENSE).
