# Andle OS

**Andle OS** is a native Android launcher and customization environment: a complete home screen, real Android widgets, a rotating Smart Stack, an App Library, an Andle notification and quick-settings panel, a floating Side Dock, a theme engine with its own identity, a 11-part Settings app and a first-run Setup Assistant.

It is a real installable Android application (Kotlin + Jetpack Compose + Material 3), not a mock-up or a web wrapper. It can be selected as the default Home app, hosts real widgets with `AppWidgetHost`, reads real device state, and stores all configuration locally.

| | |
|---|---|
| Product name | Andle OS |
| Application ID / package | `com.andle.launcher` |
| Version | 1.2.2 (versionCode 5) |
| Minimum Android | Android 10 (API 29) |
| Target / compile SDK | Android 16 (API 36) |
| Language | Kotlin 2.2 · Jetpack Compose · Material 3 |
| Build system | Gradle 8.14 Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |
| Default palette | Deep navy `#172C48` · Primary blue `#3976C6` · Light blue `#A9C7F3` · Background `#F1F4FA` |

### What's new in 1.2.2

- **Install reliability fix.** The release APK is now built with R8 minification (`isMinifyEnabled = true`, `isShrinkResources = true`), which cuts the download from **29.5 MB to about 4.3 MB**. A smaller file makes the phone download far less likely to be truncated or corrupted, which is the usual cause of Android's *"App not installed"* / *"problem parsing the package"* errors on sideloaded APKs.
- **Keep rules added** in `app/proguard-rules.pro` for the classes that are resolved by name at runtime: `WeatherWorker` (WorkManager), the notification listener and Side Dock services, and the `kotlinx.serialization` backup payloads. Hilt, Room, Compose and WorkManager keep rules come from their own libraries.
- **Same signing key as 1.2.0/1.2.1**, so this APK updates an existing v0-delivered install in place.
- **Version 1.2.2 (versionCode 5).**

### What's new in 1.2.1

- **New brand mark.** The app logo is now the green Android mascot with a leaf and a bite. It ships as the adaptive launcher icon (foreground + white background + Android 13 monochrome themed layer, generated for every density in `app/src/main/res`), as legacy square/round mipmaps, as the in-app `AndleLogo` (`core/designsystem/src/main/res/drawable-*/andle_logo.png`, drawn on a light plate so the dark gradient stays legible in dark themes) and as the notification small icon (`platform/android/src/main/res/drawable-*/ic_stat_andle.png`).
- **Version 1.2.1 (versionCode 4).**

### What's new in 1.2.0

A consolidated update and bug-fix pass on the existing project. Everything below is wired to real Android state.

- **Native navigation only.** Andle's custom Back/Home/Recents buttons, gesture hint bar and separate Recents screen are removed. Android's system navigation owns Back, Home and Recents; Back is never swallowed by a custom bar and edge swipes belong to Android.
- **Default-launcher lifecycle.** New `OverlayServiceCoordinator` follows the Home role (`RoleManager.ROLE_HOME`): overlays start when the user enabled them and Andle is default Home or in the foreground, stop when Andle loses the role, and can never be attached twice. Andle never disables another launcher's overlays — Settings explains how to turn those off in the other app.
- **Dynamic Port.** A compact pill that expands into a live-activities island: calls, media playback with transport controls, charging, hotspot, Google Maps/Waze navigation, screen recording, notifications from installed apps, device unlock, plus an Andle timer and stopwatch. Prioritised when several are live; compact and expanded states animate and respect reduced motion.
- **Side Dock crash hardening.** `SideDockService` was rewritten around the crash paths found by tracing every overlay-window call: `startForeground` failures now stop the service instead of being swallowed (which made Android throw `RemoteServiceException`), every `addView`/`removeView` is guarded and logged, hardware-config icon bitmaps are copied before drawing, views are removed after the touch frame, and the outside-tap layer is no longer focusable — so the dock cannot steal input focus and never interferes with Android's Back gesture.
- **Notification Centre split from Control Centre.** A dedicated Notification Centre (bell button in the status bar, swipe down on the left half of Home): grouped by application, expandable, swipe-to-dismiss, clear-all, group-aware dismissal and a dismiss guard so dismissed notifications do not reappear; dismissals are cancelled in Android through `NotificationListenerService`.
- **Control Centre.** iPhone 17 Pro Max-inspired tiles in Andle's own identity: connectivity cluster, vertical brightness and volume sliders (real `Settings.System`/`AudioManager`), auto-rotate, mute, hotspot shortcut, battery ring with charging state, low-battery warning and power-saving indicator, and shortcuts to the Notification Centre and settings. Brightness changes made outside Andle are observed live via a `ContentObserver`.
- **Split screen compatibility.** `SplitScreenManager.capability()` checks low-RAM devices and each app's `resizeableActivity` before requesting split-screen; unsupported cases show an explanation, the button is disabled and no success is ever claimed.
- **App Library bottom search.** The search field now sits at the bottom (TECNO CAMON 50 Pro placement) above the keyboard, with a right-edge A–Z index rail; alphabetical organisation, suggestions, recents and package-name search are preserved.
- **Settings & Setup.** New Dynamic Port section (with optional phone-state permission), rewritten Gestures & Navigation section, updated Notification/Control Centre section and Setup step; 12 settings categories.
- **Version 1.2.0 (versionCode 3).**

---

## 1. Quick start on Windows

### With Android Studio (recommended)

1. Install **Android Studio** (a version that ships Android Gradle Plugin 8.13 or newer, bundled JDK 17/21).
2. In the Android SDK Manager install **Android SDK Platform 36** and **Build-Tools 36.0.0**.
3. Choose **File → Open…** and select the project folder (the one containing `settings.gradle.kts`).
4. Wait for Gradle Sync to finish. The project uses the Gradle wrapper (Gradle 8.14.9) and downloads dependencies from Google Maven and Maven Central.
5. Connect a physical Android 10+ phone with USB debugging enabled, or start an emulator.
6. Press **Run ▶** to install the debug build, or open the **Build → Build APK(s)** menu.

### From PowerShell

```powershell
# Use the JDK bundled with Android Studio (or any JDK 17+)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Debug APK -> app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:assembleDebug

# Release APK -> app\build\outputs\apk\release\app-release.apk
.\gradlew.bat :app:assembleRelease

# Install on a connected device
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

> **Release signing:** the `release` build type is signed with the local debug keystore so the APK installs directly for evaluation. Since 1.2.2 the release build runs R8 (`isMinifyEnabled = true`, `isShrinkResources = true`); the keep rules for anything loaded by name live in `app/proguard-rules.pro`. Replace `signingConfig` in `app/build.gradle.kts` with your own release keystore before distributing Andle OS publicly.

### If the APK will not install

1. **Uninstall any existing Andle OS first.** A build you compiled yourself in Android Studio is signed with *your* debug key, and Android refuses to replace an app with a differently signed APK — it only shows *"App not installed"*. Remove the old copy (Settings → Apps → Andle OS → Uninstall), then install the new file.
2. **Phone must be Android 10 or newer** (`minSdk 29`). On Android 9 and older the installer reports *"problem parsing the package"*.
3. **Allow installs from the source you are using** — Chrome/Files → *Install unknown apps* → allow. If Play Protect shows a warning, tap **Install anyway** (the APK is signed with a debug key, not a Play key).
4. **Check the download finished.** The APK is about **4.3 MB**; if your file manager shows a much smaller size or `0 B`, download it again (compare the SHA-256 shown with the delivery message).

### Tests

```powershell
# JVM unit tests (75 tests: classifier, grid/device matrix, gestures, layout ops, notifications,
# setup steps, Side Dock rules, suggestions, backup JSON, Home + App Library view models, motion)
.\gradlew.bat :core:common:test :feature:home:testDebugUnitTest :feature:applibrary:testDebugUnitTest :app:testDebugUnitTest

# Instrumented Compose UI tests (5 tests, need a connected device or emulator)
.\gradlew.bat :app:connectedDebugAndroidTest
```

---

## 2. First launch

1. Tap **Andle OS** in your app drawer to open the Setup Assistant (or pick it from *Andle Settings → About → Setup Assistant*).
2. Step through the nine wizard screens: Welcome → Default launcher → Notification access → Overlay access → Usage access → Navigation → Appearance → Home configuration → Done. Every permission step explains what the permission is for, shows its live status and can be **skipped**.
3. Choose **Andle OS** on Android's own Home app screen. The Home role request uses `RoleManager.ROLE_HOME` on Android 10+.
4. Tap **Open Andle home**. Press Home (or swipe up) and choose Andle OS as the default Home app if you have not already.

Andle OS never grants or assumes a permission silently, never bypasses Android's permission screens and stays fully usable when optional permissions are denied.

---

## 3. What is included

### Home screen
- Status bar with **time + the dedicated Notification Centre bell** on the left and a **Control Centre button** on the right (mobile signal, Wi-Fi, power-saving leaf, battery capsule); battery percentage is drawn **inside the battery icon** by default and can be switched off (the icon stays visible). The capsule turns red with a low-battery hint at 15% or below and shows a bolt while charging. All values come from real device state (`BatteryManager`, `TelephonyManager`, `ConnectivityManager`, `PowerManager`, `Settings.Global`).
- **Dynamic Port**: a compact pill at the top that expands into a live-activities island — see below.
- Date & time widget (stacked or inline), Weather widget and the Smart Stack above the app grid.
- Adaptive app grid: **icon size 40–76 dp** (really changes the rendered icon dimensions), **grid columns 3–6**, automatic or fixed rows, independent horizontal and vertical spacing, label toggle, rounded-square icons loaded from `PackageManager` or a compatible ADL/ADW-style icon pack.
- Multiple home pages with page indicator; **long-press edit mode** with drag-to-reorder (real-time tile swapping, widget rows kept above the grid), hosted widgets that can be widened/narrowed, made tall/short, moved up/down, configured through their provider and removed, folder creation/renaming and member management, adding/removing apps, dock management, page management and removal of apps from the home screen without uninstalling them.
- Folders (glass / solid / outlined) with a full folder panel and an "add apps" picker.
- Glass dock with configurable shortcuts and optional labels.
- Suggestion row computed on-device from launch counts, recency and time of day.
- Swipe down on the clock/weather header to open the **Andle Panel** (quick settings + notifications).
- Navigation: **Android's native system navigation only.** Andle draws no Back/Home/Recents buttons, no gesture hint bar and has no separate Recents screen. On-Home swipes: swipe up = App Library (or Home when a layer is open); swipe down from the top-left half = Notification Centre; swipe down from the top-right half = Control Centre; Android's Back closes the top-most Andle layer and otherwise stays with Android.
- **Split-screen launcher** (from an app's options sheet → Split screen): choose two apps. `SplitScreenManager.capability()` checks low-RAM devices and each app's multi-window declaration first; when supported, Andle requests adjacent launch with `ActivityOptions.setLaunchBounds` + `FLAG_ACTIVITY_LAUNCH_ADJACENT`; when not, the sheet explains why, the button is disabled and no success is claimed.

### Widgets and Smart Stack
- **Real widget hosting** via `AppWidgetHost` / `AppWidgetManager` / `AppWidgetHostView`: browse installed providers, bind, place, resize (width and height), reorder, remove, persist placement in Room and clean up the host id on removal. Widgets with a configuration activity launch it and are only kept when you confirm; cancelling releases the reserved widget id. Binding only succeeds while Andle OS is the default launcher; otherwise a clear explanation is shown.
- Original Andle widgets: **date & time, weather, calendar, battery, Smart Stack**.
- Smart Stack: swipe or tap through enabled cards, **auto-rotation** (off / 15 min / 30 min / hourly), glass or solid appearance, and a **card order editor** in Settings (persisted in `smartStackOrder`).
- Weather uses Open-Meteo with no location permission: you type a city, a `WorkManager` job refreshes every 30 minutes when a network is available and the last forecast is cached for offline display.

### App Library and search
- Automatic categorisation into Social, Productivity, Entertainment, Games, Education, Finance, Utilities, Photography, Communication and Other (package/label/platform-category classifier in `core:common`).
- **Search bar at the bottom of the screen** (TECNO CAMON 50 Pro placement), kept above the keyboard with `imePadding()`; right-edge **A–Z index rail** that jumps the list to a letter.
- Category cards with app previews, category detail lists, alphabetical A–Z listing, recent apps row, suggested apps row, app actions (open, app info, uninstall, **correct category** — corrections persist in Room and always win), all updating live when packages are installed, changed or removed.

### Dynamic Port
- A compact pill (top-centre, on Andle's Home, App Library, Settings and Setup-free screens) that expands into a live-activities island with prioritisation and multiple simultaneous events (`+N` in the pill, full list when expanded).
- Real sources only: **calls** (telephony call state with optional `READ_PHONE_STATE`, otherwise `AudioManager` audio mode + dialer notifications), **media playback** (MediaSessionManager: title, artist, play/pause, next; `AudioManager.isMusicActive` fallback), **charging** (battery/plugged broadcasts + %), **hotspot** (`TetheringManager.TetheringEventCallback`), **Google Maps / Waze navigation** (ongoing navigation notification), **screen recording** (system screen-recorder notification), **notifications from installed apps** (brief peek with count), **device unlock** (`ACTION_USER_PRESENT`), and an Andle **timer + stopwatch** (monotonic clock; the timer posts a real notification when it finishes). Face-unlock specifically is not a public Android API; the unlock event uses the real unlock broadcast.
- Compact/expanded morphing, animated content size and reduced-motion support.

### Control Centre and Notification Centre (separate panels)
- **Notification Centre** (bell in the status bar, or swipe down on the left half of Home): dedicated `NotificationListenerService` list — grouped by application, expandable big text, actions, **swipe-to-dismiss**, dismiss button, **clear-all**, group-aware cancellation (`NotificationClearPlan`) and a **dismiss guard** so a dismissed notification does not reappear from a stale snapshot until its app posts it again. Every dismissal is cancelled in Android via `cancelNotification`.
- **Control Centre** (status bar button, or swipe down on the right half of Home): connectivity cluster (Wi-Fi, Bluetooth, Mobile, Airplane), vertical **brightness** slider (`Settings.System`, live `ContentObserver` so outside changes show up), vertical **volume** slider + mute (`AudioManager`, real device volume), auto-rotate (`WRITE_SETTINGS`), hotspot shortcut, battery ring with charging state, **low-battery warning** and **power-saving mode** (`PowerManager`), and shortcuts to the Notification Centre and settings.
- Both panels have their own close buttons, share Android's Back behaviour and are completely independent of each other.

### Side Dock
- One floating dock, **left or right** (never both), with a slim handle over other apps using a normal `TYPE_APPLICATION_OVERLAY` window and a foreground service (`FOREGROUND_SERVICE_SPECIAL_USE`).
- Configurable shortcuts, dock width, opacity, handle visibility/size, edge sensitivity, auto-hide, enable switch. Tap handle → animated slide-in; tap outside → closes; app launch → closes then launches. The outside-tap layer is **not focusable**, so the dock never takes input focus and Android's Back gesture still reaches the app underneath.
- Requested only with `SYSTEM_ALERT_WINDOW`; **no accessibility service is used**. If overlay access is missing or revoked the service stops itself and the settings page explains why. Overlays stop when Andle is no longer the default Home app (`OverlayServiceCoordinator`).
- **Crash fix (1.2.0):** `startForeground()` failures are no longer swallowed (they made Android throw `RemoteServiceException`); every `addView`/`removeView` is guarded, logged and attachment-checked; hardware-config icon bitmaps are copied to software bitmaps before drawing; dock views are removed after the touch frame; and a configuration change or preference edit can never attach a second handle or panel.

### Andle Settings (12 categories, searchable)
Appearance & Themes (mode, palette/accent, wallpaper colour extraction, fonts, transparency, **Reduce motion**, icon packs, saved themes, live preview) · Home Screen & Icons (live preview, icon size, grid, spacing, labels, folders, dock, pages) · Widgets & Smart Stack (stack toggles, rotation, appearance, card order, weather city, suggestions row) · Side Dock · **Dynamic Port** (enable, notification peek, optional phone-state permission, live-activity explanation) · Status Bar · **Gestures & Navigation** (gesture reference; system navigation stays Android's) · **Notification Centre & Control Centre** · App Library & Search (suggestions, recents, **package-name search**) · Privacy & Permissions (dashboard with live status + shortcuts) · Backup & Restore · About Andle OS. Every switch is wired to the repository — there are no decorative controls.

### Theme engine
- Six built-in palettes (Andle Blue default, Harbor Teal, Ember Coral, Grove Green, Amber Dawn, Graphite) plus **wallpaper-derived palettes** encoded as `custom:<hex…>` from a locally sampled wallpaper thumbnail.
- Light / Dark / Automatic modes, three font families (System, Editorial, Technical), global glass transparency, saved themes in Room `saved_themes`, live theme previews and immediate application across every screen.

### Backup & restore
- Export and import JSON through Android's Storage Access Framework (`CreateDocument` / `OpenDocument`).
- Includes layout pages and items, folders, dock, saved themes, category corrections, Smart Stack order and all preferences. Excluded: notification contents, usage history and anything not needed to rebuild the launcher. Widget placement metadata is exported as skipped items and the UI tells you which widgets must be re-added.

### Setup Assistant
- Nine screens with progress, resume from saved step, live permission status on resume, skip support, default-Home role request, a gesture reference step (no navigation-mode choice — Android owns navigation), appearance choice (light/dark/auto/default Andle theme), home configuration (icon size, columns, labels, dock shortcuts) and completion.

---

## 4. Permissions and privacy

| Permission | Why | Required? |
|---|---|---|
| Home role (`ROLE_HOME` via `RoleManager`) | Be the default launcher and host widgets | Required for launcher use |
| `QUERY_ALL_PACKAGES` + `<queries>` | Enumerate launchable apps and icon packs | Required (launcher) |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Optional weather forecast and status bar Wi-Fi state | Optional |
| `BIND_NOTIFICATION_LISTENER_SERVICE` (Notification access) | Show/dismiss notifications in the Notification Centre, media titles/controls and the Dynamic Port notification peek | Optional, user-granted in system settings |
| `SYSTEM_ALERT_WINDOW` | Floating Side Dock handle over other apps | Optional |
| `PACKAGE_USAGE_STATS` (Usage access) | Local suggestions, recent apps | Optional |
| `WRITE_SETTINGS` | Real brightness and auto-rotate control from the Control Centre | Optional |
| `READ_PHONE_STATE` | Optional: ringing/in-call state for the Dynamic Port from the telephony call state. Without it the port still uses `AudioManager` audio mode and dialer notifications | Optional, runtime request from Dynamic Port settings |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` | Side Dock foreground service notification; timer-finished alert | Only while Side Dock is enabled / a timer runs |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` (merged from AndroidX WorkManager) | Lets the single periodic weather refresh survive reboot and doze; not declared by Andle itself | Only relevant when a weather city is set |

Privacy rules implemented: settings in local DataStore, structured data in a local Room database, notifications kept in memory only, usage stats read on demand with only an in-memory snapshot (clearable from Settings), no analytics, no tracking, no upload of launcher data, least-privilege APIs only, and permission revocation is detected on resume.

---

## 5. Architecture

```
app                     com.andle.launcher — Hilt Application, single MainActivity,
                        Compose Navigation host (Home, App Library, Settings, Setup)
core:common             Pure Kotlin models, AppCategoryClassifier, GridMath, HomeLayoutOps,
                        HomeGestureInterpreter, NotificationGrouper + NotificationClearPlan +
                        NotificationDismissGuard, DynamicPortPlanner + timer/stopwatch state,
                        SetupSteps, SideDockRules, SuggestionEngine, AndleBackup (+ JVM tests)
core:designsystem       Theme engine (AndleTheme, palettes, light/dark schemes, typography),
                        motion scale (AndleMotion / LocalMotionScale),
                        components (cards, glass, controls, dialogs, backdrop, Andle icons, logo)
core:data               Room database (entities, DAOs, migrations v1→v2, schema export), DataStore
                        preferences, repositories (Home, Category/Theme, Backup)
platform:android        Android integration services: AppRepository + IconPackManager,
                        UsageStatsRepository, NotificationListenerService + NotificationRepository,
                        DynamicPortRepository (charging, calls, media sessions, tethering, navigation,
                        recording, notifications, unlock, timer/stopwatch), SideDockService/Controller/
                        views, OverlayServiceCoordinator, WidgetHostManager, PermissionRepository,
                        SystemControls, SystemStatusRepository, Weather fetcher + WorkManager job,
                        SplitScreenManager (capability checks), WallpaperPaletteExtractor
feature:home            HomeViewModel, HomeScreen, HomePages (pager, grid, drag, dock),
                        HomeOverlays (folders, sheets, split screen), HomeStatusBar,
                        DynamicPortViewModel + DynamicPortHost
feature:applibrary      AppLibraryViewModel + AppLibraryScreen (bottom search, A–Z rail, categories)
feature:notifications   NotificationsViewModel + NotificationCentrePanel,
                        ControlCentreViewModel + ControlCentrePanel
feature:sidedock        SideDockViewModel + SideDockSettingsSection
feature:widgets         AndleWidgets (clock, weather glyph, calendar, battery), SmartStackWidget,
                        HostedWidget, WidgetPickerSheet/ViewModel
feature:settings        SettingsViewModel + SettingsScreen/SettingsSections/SettingsPreviews
                        (12 categories including Dynamic Port, search index, live previews)
feature:setup           SetupViewModel + SetupScreen (9-step wizard)
```

- **Pattern:** MVVM + repository pattern, Hilt DI, Kotlin Coroutines and Flow, lifecycle-aware `collectAsStateWithLifecycle`, unidirectional state in each ViewModel.
- **Separation:** all platform APIs live in `platform:android`; Compose UI never talks to system services directly except through repositories/view models. This is the seam for a future privileged AOSP build.
- **Storage:** DataStore `andle_preferences` (typed `AndlePreferences` + `AndlePreferencesRepository`), Room `andle.db` v2 (`home_pages`, `home_items`, `folders`, `folder_apps`, `dock_shortcuts`, `saved_themes`, `widget_configurations`, `app_categories`, `user_category_corrections`) with `MIGRATION_1_2`, exported schema in `core/data/schemas`.
- **Dependency injection:** Hilt modules `DataModule` and `PlatformModule`; `@AndroidEntryPoint` services (`SideDockService`, `AndleNotificationListenerService`) and `@HiltViewModel` view models.
- **Background work:** one periodic `WorkManager` weather refresh; the Dynamic Port's sources are lazy `callbackFlow`s (they register receivers, media-session listeners, tethering callbacks and telephony listeners only while the port is composed) plus a one-second ticker that emits nothing on its own; the only persistent foreground service is the optional Side Dock, whose lifecycle follows the Home role through `OverlayServiceCoordinator`.

### Dependencies (Gradle Version Catalog)
AGP 8.13.2 · Kotlin 2.2.21 · KSP · Hilt 2.57.2 · Compose BOM 2025.12.01 (Material 3, Foundation, Animation, Material Icons Core) · Navigation Compose 2.9.5 · Lifecycle 2.9.4 · Activity Compose 1.11 · Room 2.8.4 · DataStore 1.1.7 · WorkManager 2.10.5 · Coil 3.3.0 · Kotlinx Coroutines 1.10.2 · Kotlinx Serialization JSON 1.9.0 · JUnit 4.13.2 · MockK 1.14.9 · AndroidX Test JUnit/Espresso · compileSdk/targetSdk 36 · minSdk 29 · Java 17 bytecode.

---

## 6. Android platform limits (documented, not faked)

Andle OS is an ordinary, unprivileged APK. It deliberately does **not** use hidden APIs, accessibility services to bypass restrictions, or misleading permissions. Consequences:

- **Lock screen:** Andle never replaces it; Android's lock screen stays in control.
- **System status bar:** Android owns it globally. Andle draws its own bar only on the Home screen using real device values. Swiping from the very top edge still opens the system shade; the Notification Centre opens from its bell button or by swiping down on the left half of Home, the Control Centre from its button or the right half.
- **Notification shade:** Android's shade cannot be replaced by a third-party app. The Notification Centre is an in-launcher panel using `NotificationListenerService` with user authorization. Dismissals are mirrored to Android with `cancelNotification`; ongoing and pinned notifications cannot be dismissed.
- **System navigation & Recents:** Android owns Back, Home, Recents and edge gestures; a third-party launcher cannot replace them and Andle does not try to. Andle draws no navigation controls and has no Recents screen of its own — the system Recents is the only one.
- **Default-launcher overlays:** the Home role changed while Andle is in the background is detected the next time Andle comes to the front (Home press, role picker return): Android 16's public SDK has no public role-change listener, so Andle never claims live role callbacks. Another launcher's floating overlays cannot be inspected or disabled by Andle; Settings links to Android's "Display over other apps" screen so the user can revoke them.
- **Dynamic Port scope:** the port is drawn inside Andle's own UI (Home, App Library, Settings). Drawing it over other apps would require the `SYSTEM_ALERT_WINDOW` overlay permission (the Side Dock already demonstrates that path); this build keeps it permission-free. Android exposes no face-unlock API to third-party apps — the unlock activity is the real device unlock via `ACTION_USER_PRESENT`. Media metadata/controls and the notification peek need notification access.
- **Hotspot detection:** uses `TetheringManager.TetheringEventCallback` on Android 11+; if an OEM blocks the callback the hotspot activity is simply not shown (never invented). `TetheringInterface`/API differences between Android 11–15 (`List<String>`) and Android 16 (`Set<TetheringInterface>`) are handled by compiling against API 36's signature.
- **Widgets:** binding requires Andle to be the default Home app; configurable widgets use their own configuration activities where the provider supports them.
- **Split-screen:** requested with public multi-window APIs after a capability check. Android does not let a launcher observe whether the other apps actually entered split-screen, so Andle reports "asked Android" and never claims success; unsupported devices/apps get an explanation instead.
- **Side Dock:** requires overlay permission and shows an ongoing low-priority foreground notification while enabled (Android requirement). Overlay window contents cannot be screen-captured guarantees; the dock is a normal `TYPE_APPLICATION_OVERLAY` window.

### Side Dock crash investigation (1.2.0)

The user report described a crash while using the Side Dock. No device or Logcat stream is attachable from the build host, so every overlay-window call in `SideDockService`/`SideDockViews` was traced statically for exceptions that reach the main thread; these were the concrete defects found and fixed:

1. **Swallowed `startForeground()` failure** — `ensureForeground()` wrapped `ServiceCompat.startForeground` in `runCatching` and ignored the failure. When Android refuses (background FGS start restriction on Android 12+, missing special-use type permission on 14+), the service never became foreground and the system threw `RemoteServiceException: Context.startForegroundService() did not then call Service.startForeground()` → app crash. Now a failure is logged, the service stops itself and `onStartCommand` returns `START_NOT_STICKY`.
2. **Focus stolen from the app underneath** — `openDock()` added a full-screen, **focusable** catcher window and called `catcher.requestFocus()` immediately. A focusable overlay interrupts the soft keyboard, can fail focus assignment on some OEMs and turns Back into a key event that the catcher consumed (breaking Android's Back gesture). The catcher is now `FLAG_NOT_FOCUSABLE`, `isFocusable = false`, has no key handling and `requestFocus()` is gone.
3. **Hardware bitmap drawn on a software Canvas** — `SideDockPanelView` drew `ImageBitmap` icons directly; adaptive icons/icon packs that decode to `Bitmap.Config.HARDWARE` throw `IllegalArgumentException: Software rendering doesn't support hardware bitmaps` inside `onDraw`. Icons are now copied to `ARGB_8888` in the constructor and each draw is guarded with a balanced `save`/`restoreToCount`.
4. **View removed during its own touch dispatch** — `onShortcut()` called `closeDock()` (removing the panel) synchronously from inside `dispatchTouchEvent`. Removal is now posted to the main looper so the touch frame finishes first.
5. **Unguarded window add/remove and duplicate attach** — every `addView`/`removeView` now goes through `safeAddView`/`safeRemoveView` (attachment check, try/catch, Logcat tag `AndleSideDock`), `addHandle()` refuses to attach a second handle, `openDock()` checks `dockOpen`, config changes cannot double-attach, and `onDestroy` cleans up animations, handler callbacks and foreground state.
6. **Foreground service start lifecycle** — the Side Dock is now started/stopped by `OverlayServiceCoordinator` from a foreground context (Activity onStart, HOME intent) and follows the Home role, so Andle no longer attempts background FGS starts that Android refuses.

A future AOSP integration can swap the `platform:android` implementations for privileged ones while keeping every feature module unchanged.

---

## 7. Testing and verification

Executed in the development environment (Temurin JDK 17 toolchain compiling to Java 17 bytecode, Android SDK Platform 36, Build-Tools 36.0.0, Gradle 8.14.9):

- `:core:common:test` — **61 tests, 0 failures**: `AppCategoryClassifierTest` (3), `BackupJsonTest` (2), `FullBackupRoundTripTest` (3), `DynamicPortPlannerTest` (6: prioritisation, tie-break, transient expiry, size states, duration/progress formatting, stopwatch/countdown clock maths), `GridMathTest` (5), `GridMathDeviceMatrixTest` (4), `HomeLayoutOpsTest` (12), `HomeGestureInterpreterTest` (8: swipe up/home, long swipe has no recents behaviour, pull-down split by screen half, back prioritisation, no Andle edge-Back), `NotificationDismissSyncTest` (5: group-aware dismiss, last-child summary removal, summary cancels children, ongoing protection, dismiss-guard suppression/republish), `NotificationGrouperTest` (3: grouping by application), `SetupStepsTest` (2), `SideDockRulesTest` (4), `SuggestionEngineTest` (4) — all passing.
- `:feature:home:testDebugUnitTest` — `HomeViewModelTest` (**15 tests**, MockK + coroutines-test: tile reorder persistence, widget resize/move/remove, folder create/rename rules, remove from home, dock capacity, missing-app launch, notification badge count, split-screen capability check, split-screen "asked, not claimed" message) — all passing.
- `:feature:applibrary:testDebugUnitTest` — `AppLibraryViewModelTest` (**9 tests**: correction precedence, label search, package search on/off, corrections persist, recents/suggestions gated by usage access, A–Z row model + letter index, suggestion/recent/loading row order) — all passing.
- `:app:testDebugUnitTest` — `AndleMotionTest` (**3 tests**) — all passing.
- `:app:compileDebugAndroidTestKotlin` — Compose UI tests compile: `AndleSwitchRowTest`, `AndleControlsTest` (3 tests), `AndleStatusBarTest` (notification bell and Control Centre open independently).
- `:app:assembleDebug` and `:app:assembleRelease` — successful; installable APKs (the release build uses the debug-keystore evaluation signing and is not minified).
- **Not verified here:** on-device runtime behaviour. The build sandbox has no device and no KVM (so no emulator), which also means no Logcat capture was possible; permission flows, widget binding, overlay windows, telephony/tethering callbacks and OEM-specific behaviour (Xiaomi/Huawei/TECNO battery and overlay policies) must be checked on a real phone. On-device UI tests: `gradlew :app:connectedDebugAndroidTest`. The APK is ready for `adb install` or copying to a phone.

Environment caveat: the sandbox has 8 GB RAM, so Gradle heaps are tuned in `gradle.properties` (Gradle 2 GB, Kotlin daemon 2 GB, max 2 workers) to keep parallel compilation stable.

---

## 8. Repository layout

```
andle-os/
├─ app/                  Android application module (manifest, MainActivity, navigation)
├─ core/
│  ├─ common/            models, classifier, grid math, suggestions, backup JSON (+ tests)
│  ├─ designsystem/      theme engine, tokens, components, icons, logo
│  └─ data/              Room, DataStore, repositories, schema exports
├─ platform/android/     Android system integration services
├─ feature/
│  ├─ home/              launcher home screen
│  ├─ applibrary/        App Library & search
│  ├─ settings/          Andle Settings (12 categories)
│  ├─ widgets/           Andle widgets + Smart Stack + AppWidgetHost hosting
│  ├─ notifications/     Notification Centre + Control Centre
│  ├─ sidedock/          Side Dock settings
│  └─ setup/             Setup Assistant
├─ gradle/libs.versions.toml
├─ settings.gradle.kts
└─ README.md
```

## 9. License

See `LICENSE`. Andle OS uses open-source libraries (Kotlin, AndroidX, Jetpack Compose, Material 3, Hilt, Room, DataStore, Coroutines, kotlinx.serialization, Coil, WorkManager) under their respective licenses. Interface, icon set, theme engine and launcher logic are original to Andle; no other product's proprietary assets or source code are used.
