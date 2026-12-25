# Andle OS

**Andle OS** is a native Android launcher and customization environment: a complete home screen, real Android widgets, a rotating Smart Stack, an App Library, an Andle notification and quick-settings panel, a floating Side Dock, a theme engine with its own identity, a 11-part Settings app and a first-run Setup Assistant.

It is a real installable Android application (Kotlin + Jetpack Compose + Material 3), not a mock-up or a web wrapper. It can be selected as the default Home app, hosts real widgets with `AppWidgetHost`, reads real device state, and stores all configuration locally.

| | |
|---|---|
| Product name | Andle OS |
| Application ID / package | `com.andle.launcher` |
| Version | 1.1.0 (versionCode 2) |
| Minimum Android | Android 10 (API 29) |
| Target / compile SDK | Android 16 (API 36) |
| Language | Kotlin 2.2 · Jetpack Compose · Material 3 |
| Build system | Gradle 8.14 Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |
| Default palette | Deep navy `#172C48` · Primary blue `#3976C6` · Light blue `#A9C7F3` · Background `#F1F4FA` |

### What's new in 1.1.0

A full pass over the master specification. Every change below is implemented, wired to real state and covered by tests where the logic is pure.

- **Spec gesture navigation on Home.** Swipe up = Home (or App Library when already Home), swipe up and hold = Andle Recents (hold timer now detected), swipe down from the top 160 dp = Andle Panel, swipe inward from a screen edge = Back. Edge swipes automatically skip the edge occupied by the Side Dock so the handle never conflicts.
- **Reduced motion.** New "Reduce motion" switch in Appearance plus live tracking of Android's "Remove animations" (animator duration scale). Panel, folder, recents, edit toolbar, Smart Stack card changes and page transitions scale or snap accordingly.
- **Widgets: full edit controls.** Hosted widgets can now be resized both ways (Narrow/Wide and Short/Tall), moved up/down among the page's widgets, configured through their provider's configuration activity (the widget is only kept on a confirmed result, cancelled configs release the reserved widget id) and removed. Tile reordering no longer mis-addresses items on pages that also contain widgets.
- **Adaptive grid hardening.** Horizontal spacing is fitted so six columns never drop below a 40 dp cell on 320 dp phones, and icon size shrinks below the slider floor instead of overlapping a neighbour.
- **Quick settings consistency.** The Brightness tile chip in Settings now truly controls the brightness card in the panel; the panel uses the shared notification grouper (`core:common`).
- **App Library search preference.** New "Search app package names" switch; recents/suggestions/package matching all follow the stored preferences.
- **Side Dock rules extracted** (`SideDockRules`): never runs without overlay permission, stops on revocation, shared handle transparency and shortcut capacity.
- **Setup Assistant** now builds on the shared 9-step model (`SetupSteps`).
- **Tests expanded** from 17 to 75 JVM unit tests plus 5 Compose UI tests (see section 7).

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

> **Release signing:** the `release` build type is signed with the local debug keystore so the APK installs directly for evaluation (and `isMinifyEnabled` is off so nothing is stripped). Replace `signingConfig` in `app/build.gradle.kts` with your own release keystore before distributing Andle OS publicly.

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
- Status bar with **time on the left** and **mobile signal, Wi-Fi and battery on the right**; battery percentage is drawn **inside the battery icon** by default and can be switched off (the icon stays visible). All values come from real device state (`BatteryManager`, `TelephonyManager`, `ConnectivityManager`, `Settings.Global`).
- Date & time widget (stacked or inline), Weather widget and the Smart Stack above the app grid.
- Adaptive app grid: **icon size 40–76 dp** (really changes the rendered icon dimensions), **grid columns 3–6**, automatic or fixed rows, independent horizontal and vertical spacing, label toggle, rounded-square icons loaded from `PackageManager` or a compatible ADL/ADW-style icon pack.
- Multiple home pages with page indicator; **long-press edit mode** with drag-to-reorder (real-time tile swapping, widget rows kept above the grid), hosted widgets that can be widened/narrowed, made tall/short, moved up/down, configured through their provider and removed, folder creation/renaming and member management, adding/removing apps, dock management, page management and removal of apps from the home screen without uninstalling them.
- Folders (glass / solid / outlined) with a full folder panel and an "add apps" picker.
- Glass dock with configurable shortcuts and optional labels.
- Suggestion row computed on-device from launch counts, recency and time of day.
- Swipe down on the clock/weather header to open the **Andle Panel** (quick settings + notifications).
- Navigation: **Andle gestures** (swipe up = Home, or the App Library when already Home; swipe up & hold = Andle Recents; swipe down from the top area = Andle Panel; swipe inward from a screen edge = Back, skipping the Side Dock edge) or **Andle three buttons** (original Back, Home and Recents shapes drawn in the dock area with press animation).
- **Split-screen launcher** (from edit mode → Split screen): choose two apps and request adjacent launch with `ActivityOptions.setLaunchBounds` + `FLAG_ACTIVITY_LAUNCH_ADJACENT`, falling back to sequential launch when the device or app does not support split-screen.

### Widgets and Smart Stack
- **Real widget hosting** via `AppWidgetHost` / `AppWidgetManager` / `AppWidgetHostView`: browse installed providers, bind, place, resize (width and height), reorder, remove, persist placement in Room and clean up the host id on removal. Widgets with a configuration activity launch it and are only kept when you confirm; cancelling releases the reserved widget id. Binding only succeeds while Andle OS is the default launcher; otherwise a clear explanation is shown.
- Original Andle widgets: **date & time, weather, calendar, battery, Smart Stack**.
- Smart Stack: swipe or tap through enabled cards, **auto-rotation** (off / 15 min / 30 min / hourly), glass or solid appearance, and a **card order editor** in Settings (persisted in `smartStackOrder`).
- Weather uses Open-Meteo with no location permission: you type a city, a `WorkManager` job refreshes every 30 minutes when a network is available and the last forecast is cached for offline display.

### App Library and search
- Automatic categorisation into Social, Productivity, Entertainment, Games, Education, Finance, Utilities, Photography, Communication and Other (package/label/platform-category classifier in `core:common`).
- Search bar, category cards with app previews, category detail lists, alphabetical index, recent apps row, suggested apps row, app actions (open, app info, uninstall, **correct category** — corrections persist in Room and always win), all updating live when packages are installed, changed or removed.

### Andle Panel (notifications + quick settings)
- `NotificationListenerService` used only after explicit user authorization; active notifications held **in memory only**.
- Groups by app (toggle), expandable big-text, inline reply-free actions, dismiss, clear all, media-style notification controls, session history, app badges.
- Quick settings: Wi-Fi, Bluetooth, Airplane mode, Auto-rotate, Brightness slider, Battery card, Sound, Mobile network, Device settings — direct control where Android allows it (`WRITE_SETTINGS` for brightness/rotation), otherwise documented shortcuts to Android's own panels/settings. Tile order is configurable in Settings.

### Side Dock
- One floating dock, **left or right** (never both), with a slim handle over other apps using a normal `TYPE_APPLICATION_OVERLAY` window and a foreground service (`FOREGROUND_SERVICE_SPECIAL_USE`).
- Configurable shortcuts, dock width, opacity, handle visibility/size, edge sensitivity, auto-hide, enable switch. Tap handle → animated slide-in; tap outside or Back → closes; app launch → closes then launches.
- Requested only with `SYSTEM_ALERT_WINDOW`; **no accessibility service is used**. If overlay access is missing or revoked the service stops itself and the settings page explains why.

### Andle Settings (11 categories, searchable)
Appearance & Themes (mode, palette/accent, wallpaper colour extraction, fonts, transparency, **Reduce motion**, icon packs, saved themes, live preview) · Home Screen & Icons (live preview, icon size, grid, spacing, labels, folders, dock, pages) · Widgets & Smart Stack (stack toggles, rotation, appearance, card order, weather city, suggestions row) · Side Dock · Status Bar · Navigation & Gestures · Notifications & Quick Settings · App Library & Search (suggestions, recents, **package-name search**) · Privacy & Permissions (dashboard with live status + shortcuts) · Backup & Restore · About Andle OS. Every switch is wired to the repository — there are no decorative controls.

### Theme engine
- Six built-in palettes (Andle Blue default, Harbor Teal, Ember Coral, Grove Green, Amber Dawn, Graphite) plus **wallpaper-derived palettes** encoded as `custom:<hex…>` from a locally sampled wallpaper thumbnail.
- Light / Dark / Automatic modes, three font families (System, Editorial, Technical), global glass transparency, saved themes in Room `saved_themes`, live theme previews and immediate application across every screen.

### Backup & restore
- Export and import JSON through Android's Storage Access Framework (`CreateDocument` / `OpenDocument`).
- Includes layout pages and items, folders, dock, saved themes, category corrections, Smart Stack order and all preferences. Excluded: notification contents, usage history and anything not needed to rebuild the launcher. Widget placement metadata is exported as skipped items and the UI tells you which widgets must be re-added.

### Setup Assistant
- Nine screens with progress, resume from saved step, live permission status on resume, skip support, default-Home role request, navigation choice, appearance choice (light/dark/auto/default Andle theme), home configuration (icon size, columns, labels, dock shortcuts) and completion.

---

## 4. Permissions and privacy

| Permission | Why | Required? |
|---|---|---|
| Home role (`ROLE_HOME` via `RoleManager`) | Be the default launcher and host widgets | Required for launcher use |
| `QUERY_ALL_PACKAGES` + `<queries>` | Enumerate launchable apps and icon packs | Required (launcher) |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Optional weather forecast and status bar Wi-Fi state | Optional |
| `BIND_NOTIFICATION_LISTENER_SERVICE` (Notification access) | Show/dismiss notifications in the Andle Panel | Optional, user-granted in system settings |
| `SYSTEM_ALERT_WINDOW` | Floating Side Dock handle over other apps | Optional |
| `PACKAGE_USAGE_STATS` (Usage access) | Local suggestions, recent apps | Optional |
| `WRITE_SETTINGS` | Direct brightness/auto-rotate tile control | Optional |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` | Side Dock foreground service notification | Only while Side Dock is enabled |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` (merged from AndroidX WorkManager) | Lets the single periodic weather refresh survive reboot and doze; not declared by Andle itself | Only relevant when a weather city is set |

Privacy rules implemented: settings in local DataStore, structured data in a local Room database, notifications kept in memory only, usage stats read on demand with only an in-memory snapshot (clearable from Settings), no analytics, no tracking, no upload of launcher data, least-privilege APIs only, and permission revocation is detected on resume.

---

## 5. Architecture

```
app                     com.andle.launcher — Hilt Application, single MainActivity,
                        Compose Navigation host (Home, App Library, Settings, Setup)
core:common             Pure Kotlin models, AppCategoryClassifier, GridMath, HomeLayoutOps,
                        HomeGestureInterpreter, NotificationGrouper, SetupSteps, SideDockRules,
                        SuggestionEngine, AndleBackup serialization (+ JVM unit tests)
core:designsystem       Theme engine (AndleTheme, palettes, light/dark schemes, typography),
                        motion scale (AndleMotion / LocalMotionScale),
                        components (cards, glass, controls, dialogs, backdrop, Andle icons, logo)
core:data               Room database (entities, DAOs, migrations v1→v2, schema export), DataStore
                        preferences, repositories (Home, Category/Theme, Backup)
platform:android        Android integration services: AppRepository + IconPackManager,
                        UsageStatsRepository, NotificationListenerService + NotificationRepository,
                        WidgetHostManager, SideDockService/Controller/views, PermissionRepository,
                        SystemControls, SystemStatusRepository, Weather fetcher + WorkManager job,
                        SplitScreenManager, WallpaperPaletteExtractor
feature:home            HomeViewModel, HomeScreen, HomePages (pager, grid, drag, dock),
                        HomeOverlays (folders, sheets, recents, split screen), HomeStatusBar, HomeNavBar
feature:applibrary      AppLibraryViewModel + AppLibraryScreen (categories, search, corrections)
feature:notifications   NotificationsViewModel + NotificationShadePanel
feature:sidedock        SideDockViewModel + SideDockSettingsSection
feature:widgets         AndleWidgets (clock, weather glyph, calendar, battery), SmartStackWidget,
                        HostedWidget, WidgetPickerSheet/ViewModel
feature:settings        SettingsViewModel + SettingsScreen/SettingsSections/SettingsPreviews
                        (11 categories, search index, live previews)
feature:setup           SetupViewModel + SetupScreen (9-step wizard)
```

- **Pattern:** MVVM + repository pattern, Hilt DI, Kotlin Coroutines and Flow, lifecycle-aware `collectAsStateWithLifecycle`, unidirectional state in each ViewModel.
- **Separation:** all platform APIs live in `platform:android`; Compose UI never talks to system services directly except through repositories/view models. This is the seam for a future privileged AOSP build.
- **Storage:** DataStore `andle_preferences` (typed `AndlePreferences` + `AndlePreferencesRepository`), Room `andle.db` v2 (`home_pages`, `home_items`, `folders`, `folder_apps`, `dock_shortcuts`, `saved_themes`, `widget_configurations`, `app_categories`, `user_category_corrections`) with `MIGRATION_1_2`, exported schema in `core/data/schemas`.
- **Dependency injection:** Hilt modules `DataModule` and `PlatformModule`; `@AndroidEntryPoint` services (`SideDockService`, `AndleNotificationListenerService`) and `@HiltViewModel` view models.
- **Background work:** one periodic `WorkManager` weather refresh; no polling loops, no permanent background services besides the optional Side Dock foreground service.

### Dependencies (Gradle Version Catalog)
AGP 8.13.2 · Kotlin 2.2.21 · KSP · Hilt 2.57.2 · Compose BOM 2025.12.01 (Material 3, Foundation, Animation, Material Icons Core) · Navigation Compose 2.9.5 · Lifecycle 2.9.4 · Activity Compose 1.11 · Room 2.8.4 · DataStore 1.1.7 · WorkManager 2.10.5 · Coil 3.3.0 · Kotlinx Coroutines 1.10.2 · Kotlinx Serialization JSON 1.9.0 · JUnit 4.13.2 · MockK 1.14.9 · AndroidX Test JUnit/Espresso · compileSdk/targetSdk 36 · minSdk 29 · Java 17 bytecode.

---

## 6. Android platform limits (documented, not faked)

Andle OS is an ordinary, unprivileged APK. It deliberately does **not** use hidden APIs, accessibility services to bypass restrictions, or misleading permissions. Consequences:

- **Lock screen:** Andle never replaces it; Android's lock screen stays in control.
- **System status bar:** Android owns it globally. Andle draws its own iPhone-inspired bar only in its Home destination using real device values, and hides the system status bar icons for its own window only while that bar is shown. Swiping from the very top edge still opens the system shade; the Andle Panel opens by swiping down on the clock/weather header.
- **Notification shade:** Android's shade cannot be replaced by a third-party app. The Andle Panel is an in-launcher panel using `NotificationListenerService` with user authorization.
- **System navigation & Recents:** a third-party launcher cannot replace protected system navigation in other apps. Andle's gesture and three-button modes operate on the Andle home screen; **Andle Recents** is Andle's own recent-apps switcher using supported activity launches. Deeper replacement requires a privileged/AOSP build.
- **Widgets:** binding requires Andle to be the default Home app; configurable widgets use their own configuration activities where the provider supports them.
- **Split-screen:** requested with public multi-window APIs; devices/apps that do not support it fall back to sequential launch and the result is reported rather than promised.
- **Side Dock:** requires overlay permission and shows an ongoing low-priority foreground notification while enabled (Android requirement).

A future AOSP integration can swap the `platform:android` implementations for privileged ones while keeping every feature module unchanged.

---

## 7. Testing and verification

Executed in the development environment (JDK 21 toolchain compiling to Java 17 bytecode, Android SDK Platform 36, Build-Tools 36.0.0):

- `:core:common:test` — 51 tests: `AppCategoryClassifierTest` (3), `BackupJsonTest` (2), `FullBackupRoundTripTest` (3), `GridMathTest` (5), `GridMathDeviceMatrixTest` (4, 5 screen widths × 3–6 columns × 3 icon sizes × 3 spacings × label toggle), `HomeLayoutOpsTest` (12: tile reorder with widgets, app/folder add, folder create/remove, page add/move/remove, widget add/remove/resize/move), `HomeGestureInterpreterTest` (9: swipe up/home, hold→recents, pull-down panel, edge back, Side Dock edge exclusion, back prioritisation), `NotificationGrouperTest` (3), `SetupStepsTest` (2), `SideDockRulesTest` (4: permission denial, revocation, handle alpha, capacity), `SuggestionEngineTest` (4) — all passing.
- `:feature:home:testDebugUnitTest` — `HomeViewModelTest` (14 tests, MockK + coroutines-test: tile reorder persistence, widget resize/move/remove, folder create/rename rules, remove from home, dock capacity, missing-app launch, Side Dock permission denial/start/stop) — all passing.
- `:feature:applibrary:testDebugUnitTest` — `AppLibraryViewModelTest` (7 tests, MockK: correction precedence, label search, package search on/off, corrections persist, recents/suggestions gated by usage access) — all passing.
- `:app:testDebugUnitTest` — `AndleMotionTest` (3 tests) — all passing.
- `:app:compileDebugAndroidTestKotlin` — 5 Compose UI tests compile (`AndleSwitchRowTest`, `AndleNavBarTest` Back/Home/Recents, `AndleControlsTest` choice field, filter chip, value row).
- `:app:assembleDebug` — successful; installable **app-debug.apk**.
- `:app:assembleRelease` — successful with the debug-keystore evaluation signing; **app-release.apk**.
- Manual verification on device/emulator is still recommended for permission flows, widget binding/configuration and OEM-specific behaviour (especially battery optimisation and overlay handling on Xiaomi/Huawei/TECNO devices). On-device tests: `.\gradlew.bat :app:connectedDebugAndroidTest`.

Environment caveat: the build sandbox has 8 GB RAM and no emulator, so APKs were compiled and signed but not booted on a device here. The debug APK is ready for `adb install` or copying to a phone.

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
│  ├─ settings/          Andle Settings (11 categories)
│  ├─ widgets/           Andle widgets + Smart Stack + AppWidgetHost hosting
│  ├─ notifications/     Andle Panel
│  ├─ sidedock/          Side Dock settings
│  └─ setup/             Setup Assistant
├─ gradle/libs.versions.toml
├─ settings.gradle.kts
└─ README.md
```

## 9. License

See `LICENSE`. Andle OS uses open-source libraries (Kotlin, AndroidX, Jetpack Compose, Material 3, Hilt, Room, DataStore, Coroutines, kotlinx.serialization, Coil, WorkManager) under their respective licenses. Interface, icon set, theme engine and launcher logic are original to Andle; no other product's proprietary assets or source code are used.
