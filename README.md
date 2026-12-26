# Andle OS

**Andle OS** is a native Android launcher and customisation environment: the original v1.2.2 main home screen (clock, weather, Smart Stack, suggestions and icons), two application pages that continue the grid, and a Categories page that follows them; the v1.2.2 **app drawer** that rises from the bottom when you swipe up on the first page; real Android widget hosting with a rotating Smart Stack you can add your own widgets to; folders and hidden apps; a Dynamic Bar that frames the front-camera cutout; a floating Side Dock; an encrypted **Conceal** vault; a theme engine; wallpaper with a depth effect; and a 20-section Settings app.

It is a real installable Android application (Kotlin + Jetpack Compose + Material 3), not a mock-up or a web wrapper. It can be selected as the default Home app, hosts real widgets with `AppWidgetHost`, reads real device state, and stores all configuration locally.

| | |
|---|---|
| Product name | Andle OS |
| Application ID / package | `com.andle.launcher` |
| Version | 1.4.1 (versionCode 8) |
| Minimum Android | Android 10 (API 29) |
| Target / compile SDK | Android 16 (API 36) |
| Language | Kotlin 2.2 · Jetpack Compose · Material 3 |
| Build system | Gradle 8.14 Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |
| Default palette | Deep navy `#172C48` · Primary blue `#3976C6` · Light blue `#A9C7F3` · Background `#F1F4FA` |
| Made in | Nigeria — Dbuili Technologies Inc. |

---

## 0. What is new in 1.4.1

### A. The 1.2.2 app drawer is back on swipe up
- Swiping up on the first Home page raises the **app drawer** again: the v1.2.2 App Library as a panel that slides up from the bottom over Home — every visible app sorted A–Z with the A–Z jump rail, the category cards, "Recently used", "Suggestions", and the search field at the bottom (above the keyboard).
- Long-press an app in the drawer for its action sheet: category correction (with "Reset to automatic"), **Add to Home**, **Hide app**, App info and Uninstall. Hidden apps never appear in the drawer, its search results or its suggestions.
- Close the drawer by dragging its grabber down, tapping the dimmed area above it, pressing Back, opening an app, or tapping the close button. Opening an app closes it automatically.
- Swiping up anywhere else keeps its v1.2.2 meaning: from page 2, 3 or the Categories page it returns to the first page; in edit mode, with a folder open or with the drawer showing it does nothing. The Categories page is still the page after the last app page and Settings → Categories still opens it.

### B. Swipes no longer misbehave
- The Home swipe detector (`HomeScreen`) now measures a real vertical gesture: it compares where the finger started with where it ended, requires the upward travel to be at least as long as the sideways travel (`HomeGestureInterpreter.isUpwardSwipe`), and ignores any gesture a child already claimed (the pager's horizontal scroll, the Smart Stack's own swipe, a hosted widget, a folder drag).
- Previously the detector accumulated every tiny vertical wobble of a horizontal page swipe and did not look at sideways travel, so paging between pages could pop the drawer; the pointer handler also restarted whenever the page changed. It now reads the current state through `rememberUpdatedState`, so a gesture in progress is never dropped.
- The Smart Stack's swipe ignored the current card (its gesture handler was never restarted when the card changed), so after the first card a swipe always landed on card 2; it now cycles from the card that is actually showing.

### C. The in-app status bar is removed
- The Home screen no longer draws Andle's own status bar (clock, signal, Wi-Fi, battery). Android's system status bar is the only one, so the time and battery are never shown twice. `HomeStatusBar` and its instrumented test are gone and the **Status Bar** section is removed from Settings (20 sections remain); the **Clock style** choice moved into **Settings → Widgets** for the clock widget and the Smart Stack clock card.
- Home keeps `statusBarsPadding()`, so content still starts below the system status bar and the camera cutout.

### D. Widgets and the Smart Stack
- Adding a widget to the **Smart Stack** (Home edit mode → Widgets → **Smart Stack** → pick a widget) is confirmed in the sheet, counts the stack's widgets, and tells you when the stack is hidden in Settings. Providers that need a configuration activity are still added only after you confirm there.
- A hosted app widget inside the Smart Stack now keeps its own touches (taps, buttons, lists): its card no longer steals them to cycle the stack. A small circular arrow on the card cycles to the next card, the dots still show the position, and automatic rotation continues to work. Built-in cards keep tap and vertical-swipe cycling, whose direction now starts from the card on screen.
- Widgets that are no longer bound (their app was uninstalled, or the host lost them) show a "Widget unavailable" note instead of an empty box, on Home pages and in the Smart Stack.

---

## 0. What was new in 1.4.0

### 0.1 The main home screen is the v1.2.2 home screen again
- 1.3.0 had cleared Page 1 of icons, leaving a large empty gap below the suggestions row. Page 1 now carries the first three rows of app icons beneath the clock, weather, Smart Stack and suggestions — exactly like v1.2.2 — while Page 2 and Page 3 continue the grid.
- **Upgrade repair**: on first launch after installing 1.4.0 over 1.3.0, `HomeRepository.restoreMainPageApps` moves the first rows of apps from Page 2 back onto the empty Page 1 (once, guarded by `mainPageRestored`). Fresh installs seed Page 1 directly.
- App pages now get the **full height** of the screen for their grid (the main page's header height no longer shrinks them), so the icon rows that 1.3.0 clipped at the bottom of Page 2/3 are visible again.

### 0.2 Side Dock crash fixed (root cause)
- `SideDockHandleView` and `SideDockCatcherView` registered `setOnClickListener { performClick(); … }` while overriding `performClick()` to call `super.performClick()`. `View.performClick()` invokes the registered listener, so every tap on the handle (or outside the dock) recursed infinitely and crashed the launcher with a `StackOverflowError`.
- Both views now handle clicks directly in `performClick()` with no listener, and `SideDockService.openDock()` is wrapped so a dock that cannot open logs and cleans up instead of taking the app down.

### 0.3 Dynamic Bar taps work
- **Overlay** (`DynamicBarOverlayService`): the bar's hit rectangle is now computed whenever the view is sized/drawn (it was only set inside `onDraw`, so the first touch could miss), and expanding requests a layout pass so the card window always grows.
- **In-app fallback** (no overlay permission): Android's status-bar window sits above every app window in the status-bar band and consumes taps there, which is why tapping the capsule did nothing. The in-app bar now also accepts taps on an invisible band directly beneath the status bar, centred on the capsule, and the expanded card is laid out with its own width (it used to be squeezed to the width of the bar).

### 0.4 Categories replaces the old library page
- The old library section is gone from the interface, settings, navigation, onboarding, README and website; the section is called **Categories** everywhere. The destination after the last app page lists every non-empty category as a card with its app count and a preview of its icons, opens a category to show all of its apps, searches any visible app by name (and package name when enabled), keeps the recently-used row, and still allows correcting an app's category by long-pressing it. The Gradle module is now `:feature:categories`.
- Categories update automatically when apps are installed or removed, every app appears in exactly one category (Apps that fit nothing land in **Other**), and hidden apps are removed from every list.

### 0.5 Hide apps
- Long-press an app on Home (edit mode) or in Categories → **Hide app**. Hidden apps disappear from Home, the app pages, the dock, the Side Dock, Categories, search and suggestions without being uninstalled.
- Restore them in **Settings → Categories → Hidden apps** (one by one or "Show all"). Preferences persist in DataStore.

### 0.6 Add widgets to the Smart Stack
- The widget picker (Home edit mode → Widgets) now has a **Home page / Smart Stack** switch. Choosing Smart Stack binds a real Android widget with `AppWidgetHost` and adds it to the rotating Smart Stack, including providers that need a configuration activity.
- Stack order stores these as `widget:<id>` tokens alongside `clock`, `weather`, `calendar`, `battery`; Settings → Smart Stack lists them and can reorder or remove them. Rotation (5 / 15 / 30 / 60 minutes), swipe and tap cycling include the added widgets.

### 0.7 Folders
- Creating a folder is easier to find: in edit mode long-press an app → **Select for new folder**, tap one more app, then **New folder (n)**. The toolbar prompts you when exactly one app is selected. Renaming, deleting, adding/removing apps and removing a folder from Home without uninstalling still work as before.

---

## 1. What 1.3.0 introduced (system-wide update)

### 1.1 Screen dimensions and system interface
- Every screen is built with `WindowInsets` (status bar, navigation bar, IME, display cutout) and `BoxWithConstraints`; icons, widgets, panels and the dock scale from the real available space (`GridMath.gridSpec` adapts columns, rows, icon size and spacing so nothing overlaps or clips on any density or aspect ratio).
- **Andle's own notification centre and control centre were removed completely** (their panels, status-bar buttons, swipe-down gestures, settings and module are gone). Android's native notification shade and Quick Settings must be pulled down from the system status bar and stay the only ones; Andle never intercepts top-edge pull-downs.
- Andle's status bar follows the active theme through `WindowCompat.getInsetsController` (light/dark icons), drawn edge-to-edge around the cutout without touching the camera cutout itself.

### 1.2 Dynamic Bar (complete redesign)
- A black capsule drawn **around the physical front-camera cutout** using `DisplayCutout.boundingRects` (the cutout is never covered; dimensions come from the real cutout, not a generic pill).
- Theme-coloured icons (the active palette's primary colour), smooth animations and reduced-motion support (`LocalMotionScale`).
- Shows real device state only:
  - **Hotspot** — hotspot icon on one side, connected device count on the other when the Android build exposes it, otherwise the icon alone. Tapping expands hotspot information with a shortcut to Android's hotspot settings. Android does not allow ordinary apps to toggle the hotspot or always read the client list — the bar does not pretend to.
  - **App notifications** — per-app icon on one side and that app's live notification count on the other, from `NotificationListenerService`. Clearing notifications in the native shade lowers the count immediately; a dismissed notification is never recreated.
  - **Music** — music icon on one side, album cover on the other, title/artist and prev / play-pause / next controls (MediaSessionManager).
  - **Charging** — charging, fully charged, plugged in, low battery and battery level changes. **The timer and stopwatch were removed completely.**
  - Calls and navigation (Maps/Waze) remain as extra real signals.
- **Multiple simultaneous activities** cycle automatically every 4.2 s; a small circular dot shows more activities are waiting; tapping the bar expands a card with details and controls, and the dot switches manually.
- Two renderings share one activity source: `DynamicBarHost` (Compose, in-app, positioned from `rootWindowInsets.displayCutout`) and `DynamicBarOverlayService` (a `TYPE_APPLICATION_OVERLAY` window over other apps when "Display over other apps" is granted). The overlay window is only as large as the bar, is `NOT_FOCUSABLE` and `NOT_TOUCH_MODAL`, so touches elsewhere, the keyboard, Back gesture, native shade and Quick Settings keep working.

### 1.3 Side Dock
- **Up to 14 applications**; four visible at once with the **plus button in the fifth slot**; with 13 apps the plus button is the 14th slot; at 14 apps the plus button is hidden; removing an app restores it.
- The panel always keeps its original dimensions; more apps scroll inside it (drag to scroll, scroll indicator drawn). Reordering, adding and removing live in Settings → Side Dock, which includes a **live preview** and opens directly when the overlay's plus button is tapped.
- Left or right edge, opacity, width, handle size/visibility, edge tap area; non-focusable outside-tap layer so it never steals input focus or Android's Back gesture.
- Crash hardening from 1.2.0 retained (guarded `addView`/`removeView`, foreground-start failure stops the service, hardware bitmaps copied, views removed after the touch frame, single instance).
- Both overlays are owned by `OverlayServiceCoordinator`: they start when enabled and Andle is default Home or foreground, stop when the role is lost or the permission is revoked, and never touch another launcher's overlays.

### 1.4 Home screen structure
- **Page 1 — Main**: clock + weather, Smart Stack, suggestions, the first three rows of app icons (like v1.2.2) and any widgets the user adds.
- **Page 2 / Page 3 — Applications**: the app grid continues with the full available height; apps spill onto further pages automatically when a page is full (capacity-aware seeding in `HomeRepository`).
- **Following the last page — Categories**, always rendered inside the Home pager. Extra pages can still be added.
- Existing layouts are never re-seeded; the 1.4.0 upgrade repair only runs once on an empty main page.

### 1.5 Categories
- A 2-column grid of category cards (Social, Productivity, Entertainment, Games, Education, Finance, Utilities, Photography, Communication, Other) — each shows the category name, app count and a preview of its icons. Tapping a card opens the category and lists every app in it.
- Search field at the top; results alphabetical with letter headers; matches app names and (optionally) package names. Hidden apps never appear.
- Recently used row (when usage access is granted) and an app action sheet (open, add to Home, hide, app info, uninstall, move to a category, reset category).
- Live updates on install/uninstall/change via the package broadcast flow; missing icons fall back to a placeholder inside `AppIcon`.

### 1.6 Home gestures and editing
- Long-press an empty area → edit mode; the **bottom dock is replaced by three options: Wallpaper, Widgets, Settings** (Andle Settings, never Android Settings). The existing edit toolbar (add app, create folder, add page, page manager, done) is preserved.
- Editing keeps X/remove on items, move between pages, folders (create, rename, delete, horizontal swiping through folder pages, add/remove apps), widget resize/move/remove, app-specific long-press options.
- Bottom dock: rearranged by long-press drag; dock shortcuts also managed with a live preview in Settings → Bottom Dock; folders are never placed in the dock.

### 1.7 Widgets and Smart Stack
- Real hosting via `AppWidgetHost` / `AppWidgetManager` / `AppWidgetHostView`: browse, bind, place, resize (width/height), move, configure, remove, persisted in Room.
- Smart Stack: up to four Andle cards, reorder editor, appearance, and rotation options **Off / 5 min / 15 min / 30 min / Hourly** — 5 minutes is listed before 15 minutes.

### 1.8 Wallpaper and depth effect
- Five built-in wallpapers (Andle Blue, Dune, Tide, Grove, Night) shipped as assets, custom photo picker (copied to private storage, scaled and cropped), live preview, apply to Andle and to Android's system wallpaper, or return to Android's own wallpaper.
- **Depth effect** using on-device ML Kit subject segmentation (`com.google.mlkit:segmentation-selfie`): the subject is cut out with a feathered edge, the background is softened, and the Home screen draws background → clock → subject so the subject overlaps the clock. When no clear subject is found or segmentation is unavailable the photo gracefully falls back to a normal wallpaper with a message.

### 1.9 Live customisation previews
- Settings → Home screen previews the real grid (icon size, columns, spacing, labels); Settings → Bottom Dock and → Side Dock show live previews; Settings → Themes renders the real theme engine; Settings → Wallpaper previews the actual chosen bitmap. All previews read the live preference state.

### 1.10 Conceal — encrypted private vault
- Opened from **Gesture and Navigation → Conceal** or a **two-finger upward swipe on Home**.
- Activation asks for the device biometric or screen lock through `BiometricPrompt` (biometric or device credential), with `KeyguardManager` confirmation as fallback and a clear message when no device lock exists.
- First-time setup: numeric PIN (4–8 digits) **or** 3×3 pattern (drag to connect ≥ 4 dots), confirmation, recovery question (presets or custom) and answer, then the vault opens.
- Cryptography (`core:common/conceal/VaultCrypto`): PBKDF2-HMAC-SHA256 (120 000 iterations) derives a key from the secret; a random 256-bit master key wraps the vault and is itself wrapped once with the PIN/pattern key and once with the recovery-answer key; files are sealed with AES-256-GCM (random 12-byte IV per file); only one-way verifiers are stored. No PIN, pattern, recovery answer or key is stored in plaintext.
- Categories swiped horizontally: **Pictures, Audio, Videos, Documents, Other**. Import through the Storage Access Framework (multiple files), encrypted previews (images inline; other types decrypted to app-private cache only), export after authentication, delete, storage totals.
- Five wrong attempts require the recovery question; correct answers allow choosing a new PIN/pattern (the master key is re-wrapped, files stay intact); wrong recovery answers are throttled with an expanding lockout and only true/false is revealed. Changing the PIN/pattern and the recovery question is available after authentication in Conceal's settings.
- **Intruder Selfie** (opt-in, asks CAMERA permission): after 3 failed attempts while the unlock screen is in the foreground, a front-camera photo is captured with Camera2, sealed with an Android Keystore AES key and shown only inside the unlocked vault (newest 20 kept). No background camera use.
- Concealed files live in app-private storage (`allowBackup=false`) and never appear in Categories, suggestions or anywhere else in Andle.

### 1.11 Split screen and floating windows
- **Split Screen** setting: capability detection (low-RAM devices are excluded; each app's multi-window declaration is checked), pick two apps, ask Android with adjacent launch + launch bounds. Unsupported cases display exactly **"This is not supported by your device."**
- **Floating Windows** setting: detects freeform support (`persist.sys.enable_freeform` system property, not low-RAM) and picture-in-picture; when supported, asks Android to open an app in a `setLaunchBounds` window; otherwise selecting an app displays exactly **"This is not supported by your device."** No fake split or floating UI is created.
- The Home app options sheet's "Split screen…" still works and now shows the exact unsupported message.

### 1.12 Weather and location
- Provider abstraction with three keyless providers selectable in Settings → Widgets: **Open-Meteo**, **MET Norway** and **wttr.in** (none hard-coded as the only option).
- "Use my current location" requests COARSE/FINE location, uses Android's location services (last known fix from any enabled provider) and reverse-geocodes the city; denial or no fix falls back to typing a city.
- 30-minute WorkManager refresh with the selected provider, offline cache, graceful handling of denied permission, unavailable location or forecast.

### 1.13 Setup Assistant
- Nine polished steps with progress, permission explanations and live status, skip support, default Home request, gestures, appearance and home configuration; replay from Settings → Setup Assistant or About.
- **Replay is non-destructive**: it only rewinds the tour to step 1; it never resets the launcher, settings, home arrangements, widgets, dock, Conceal or first-run state.

### 1.14 Feedback
- Settings → Feedback composes an email to **andle@gmail.com** through the user's mail app (`ACTION_SENDTO`), so the sender is the user's real email account. The optional "Your email" field is included in the body, never invented. If no mail app can open, the full message is copied to the clipboard with a clear fallback notice.

### 1.15 About and Updates
- About displays **"Andle OS is made in Nigeria by Dbuili Technologies Inc."**
- Updates shows exactly: *"Users can check for new Andle OS releases by visiting GitHub and opening the Releases section."* with a working link to **https://github.com/godbuild/andle-os/releases** and an optional "Check now" that reads the latest release from the GitHub API. Andle does not claim automatic updates.

### 1.16 Settings (20 sections, searchable)
Home screen · Application icons · Widgets · Smart Stack · Bottom Dock · Side Dock · Dynamic Bar · Wallpaper · Themes · Gesture and Navigation · Conceal · Split Screen · Floating Windows · Categories · Privacy & Permissions · Backup & Restore · Setup Assistant · Feedback · Updates · About Andle OS. Every control is wired to the repository — there are no decorative switches — and preferences persist in DataStore. (The Status Bar section was removed in 1.4.1 with Andle's own status bar; Clock style moved to Widgets.)

### 1.17 Overlay and gesture management
- `OverlayServiceCoordinator` owns Side Dock and Dynamic Bar lifecycles independently under one Home-role/foreground policy; permissions are requested only when needed (overlay, notifications, usage, phone state, camera, location).
- Dynamic Bar never intercepts unrelated touches; Side Dock never blocks Back; the in-app Dynamic Bar steps aside while the overlay service is drawing.
- Andle does not modify other apps' overlays or protected system components.

### 1.18 Performance and reliability
- No timer/stopwatch ticker, no unused services; overlay views are attached once and removed on destroy; bitmap configs are copied before software drawing; lifecycle (screen off/on, rotation, package changes, permission revocation, process recreation, preferences persistence) is handled; unavailable hardware (no front camera, no cutout, no freeform, no freeform property) degrades gracefully.

---

## 2. Build

```powershell
# JDK 17+ (Android Studio's bundled JDK works)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

.\gradlew.bat :app:assembleDebug      # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:assembleRelease    # app\build\outputs\apk\release\app-release.apk (R8 minified)

# JVM unit tests
.\gradlew.bat :core:common:test :feature:home:testDebugUnitTest :feature:categories:testDebugUnitTest :app:testDebugUnitTest
```

The release build type is signed with the local debug keystore so evaluation APKs install directly; replace `signingConfig` in `app/build.gradle.kts` with your own release keystore before distributing publicly. The APK is R8-minified and about 44 MB: the bundled on-device ML Kit selfie-segmentation engine carries ~18 MB of native code each for `arm64-v8a` and `armeabi-v7a`. The debug APK also ships the x86 emulator ABIs.

### If the APK will not install
1. Uninstall any earlier Andle OS build signed with a different key first (Android shows "App not installed" otherwise).
2. The phone must be Android 10 or newer.
3. Allow installs from the app you downloaded with; accept Play Protect's "Install anyway" for a debug-signed APK.

---

## 3. Permissions

| Permission | Used for | Optional |
|---|---|---|
| Home role (`ROLE_HOME`) | Being the default launcher and hosting widgets | Required for full launcher use |
| `QUERY_ALL_PACKAGES` + `<queries>` | Listing launchable apps and icon packs | Required |
| `SYSTEM_ALERT_WINDOW` | Side Dock handle and Dynamic Bar above other apps | Optional (in-app bar and dock editing still work) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` | Low-priority service notifications for Side Dock / Dynamic Bar | Optional |
| Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`) | App notification counts and media controls in the Dynamic Bar | Optional |
| `PACKAGE_USAGE_STATS` | On-device suggestions and recents | Optional |
| `READ_PHONE_STATE` | Call activity in the Dynamic Bar | Optional |
| `CAMERA` | Conceal Intruder Selfie only (foreground, opt-in) | Optional |
| `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` | "Use my current location" for weather | Optional |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Weather providers and GitHub release check | Optional |

---

## 4. Known Android limitations (documented, not faked)

- **Hotspot**: apps cannot toggle the hotspot or always read the connected-client count; the bar shows the count only when the build exposes `TetheringManager.requestConnectedClients`, and its shortcut opens Android's hotspot settings.
- **Status bar / Quick Settings**: a third-party launcher cannot replace Android's status bar or Quick Settings across apps. Since 1.4.1 Andle draws no status bar of its own; Android's status bar is the only one.
- **Freeform windows** are a system/OEM feature; `setLaunchWindowingMode` is not public API, so Andle asks with `setLaunchBounds` and reports "This is not supported by your device." when unavailable.
- **Conceal and apps**: a launcher cannot hide other apps' private data or system files; Conceal encrypts files the user imports. Wi-Fi/Bluetooth/airplane tiles of the removed Control Centre are now left to Android's Quick Settings.
- **Intruder Selfie** only captures while the unlock screen is open (Android 11+ foreground camera rules); if the camera is busy or permission is missing no photo is taken.
- **Depth effect** needs a clear subject; photos without one keep a normal wallpaper.

---

## 5. Project layout

```
app/                     Application module (MainActivity, AndleApp, navigation, manifest)
core/common/             Pure Kotlin model + logic: layout math, gestures, classifier, suggestions,
                         Dynamic Bar planner, Side Dock rules, Conceal crypto, wallpaper catalog
core/data/               Room database, DAOs, DataStore preferences, repositories
core/designsystem/       Theme engine, palettes, typography, shared components and icons
platform/android/        Android integrations: app repository, notifications, Dynamic Bar
                         (repository, controller, overlay service/view), Side Dock service/views,
                         Conceal vault + intruder capture, wallpaper controller (ML Kit depth),
                         weather providers + location, split screen, floating windows, overlays
feature/home/            Home screen, Main header, pager (Main / app pages / Categories page),
                         edit dock, Dynamic Bar host, widget picker
feature/categories/      Categories (category cards, open-category app list, search, recents, hide app, category corrections)
feature/widgets/         Andle widgets and Smart Stack, hosted widget wrapper
feature/sidedock/        Side Dock settings (14 apps, live preview)
feature/conceal/         Conceal UI (activation, PIN/pattern, recovery, vault, settings)
feature/settings/        Settings overview, 20 sections, live previews, new sections
feature/setup/           Setup Assistant
```

## 6. Tests

JVM unit tests cover the pure logic and view models: classification, grid/device matrix, gestures (including the upward-swipe direction rule and the drawer's Back behaviour), layout ops, notifications, setup steps, Side Dock rules (including the 14-app capacity and plus-button slots), suggestions, backup JSON, Home + Categories view models, app drawer rows, motion, the Dynamic Bar planner (ordering, cycling, counts, charging states), Smart Stack rotation order and Conceal cryptography. Instrumented Compose tests (controls, switch rows) need a connected device or emulator.

## 7. License

MIT — see `LICENSE`.
