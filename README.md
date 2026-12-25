# Andle OS

A native Android launcher and customization environment for Android 10+ (API 29). Built with Kotlin, Jetpack Compose and Material 3. Installable APK, package `com.andle.launcher`.

Andle OS combines an iOS-style home screen interaction model (rounded-square icons, glass dock, Smart Stack, gesture/three-button navigation), HiOS-style colourful settings, and a theme engine with its own identity — deep navy `#172C48`, primary blue `#3976C6`, light blue `#A9C7F3` and soft background `#F1F4FA` in the default *Andle* palette.

## What is implemented

**Home screen**
- Andle status bar (time left; signal, Wi-Fi and battery right; battery percentage inside the icon), date & time, weather widget, Smart Stack, adaptive suggestion strip, grid pages, glass dock and navigation controls.
- Long-press edit mode: drag/rearrange icons, create and rename folders, remove apps from home without uninstalling, move apps between pages, add/remove/reorder pages, add and manage supported Android widgets.
- Icon size, grid columns, fixed or automatic rows, horizontal/vertical spacing, labels, folder style, dock shortcuts — all persisted.
- Icons loaded from PackageManager, with compatible ADW-style icon pack support (`IconPackManager`).

**Widgets**
- Real Android widget hosting via `AppWidgetHost` / `AppWidgetManager` (`WidgetHostManager`, `HostedWidget`), with picker, placement, resize metadata and removal.
- Built-in Andle widgets: date & time, weather, calendar, battery, Smart Stack.
- Smart Stack: reorderable cards, per-card enable/disable, optional timer rotation (15 min / 30 min / 1 h), glass or solid style.

**App Library & suggestions**
- Search, alphabetical list, automatic categories (Social, Productivity, Entertainment, Games, Education, Finance, Utilities, Photography, Communication, Other), recents row and suggestions row. Manual category corrections persist and win over automatic classification.
- Suggestions use local usage signals (`UsageStatsManager`, only when granted) plus time of day; all local, no network.

**Andle Panel**
- In-launcher pull-down panel with notifications (`NotificationListenerService` with explicit authorization: list, expandable, dismiss, clear all, per-app grouping, session-only history) and quick settings (Wi-Fi, Bluetooth, airplane mode, brightness, battery, sound, auto-rotate, mobile network, device settings). Where Android does not allow direct control, the tile opens the matching system screen.

**Side Dock**
- One floating edge handle (left **or** right), enabled by the user, hosted by `SideDockService` as a foreground service with a normal `SYSTEM_ALERT_WINDOW` overlay. Tap to open, tap outside/Back/launch closes. Configurable size, transparency, edge sensitivity, shortcuts order.

**Navigation & multi-window**
- Andle gestures (swipe up → App Library, swipe up & hold → Andle Recents, swipe down on header → panel) or original Andle three-button controls (Back / Home / Recents).
- Andle split-screen chooser that starts Android's supported split-screen / multi-window intents where available.

**Settings** — 11 sections with a search bar and live previews: Appearance & Themes (4 palettes, light/dark/system, wallpaper colour extraction, font, transparency, icon packs, saved themes, theme export/import via backup), Home Screen & Icons, Widgets & Smart Stack, Side Dock, Status Bar, Navigation & Gestures, Notifications & Quick Settings, App Library & Search, Privacy & Permissions dashboard, Backup & Restore (SAF document picker, JSON), About Andle OS.

**Setup assistant** — 9-step first-launch wizard: welcome, default launcher role, notification access, overlay access, usage access, navigation mode, appearance, home screen layout, completion. Every optional permission can be skipped and is revisited from Settings; progress is saved.

**Data** — Jetpack DataStore preferences, Room database (pages, items, folders, dock shortcuts, saved themes, widget config, category corrections — schema exported under `core/data/schemas`), kotlinx.serialization JSON backup.

## Honest platform limits

Andle is a normal, installable third-party launcher and does not use privileged APIs, hidden APIs or accessibility services to bypass restrictions. Consequently:
- The **system** status bar, notification shade, lock screen, system Recents and system navigation in other apps stay under Android's control. Andle's status bar, panel, Recents and navigation act on the Andle home screen only (and the Recents overlay uses supported activity launches).
- Andle hosts widgets only while it is the default Home app.
- Third-party widget internal state is not part of backups; widgets may need re-adding after restore.
- Release builds are unsigned debug-style artifacts unless you configure your own signing key.

## Privacy

Settings and layouts stay on the device. Notification contents are held in memory only. Usage data is read on demand and never uploaded. The only network use is the optional weather widget (Open-Meteo, using the city you type). Backups are written only where you choose through Android's document picker.

## Project layout

```
app                     Single activity, NavHost (home / settings / settings/{section} / app library / setup), manifest, launcher icon
core:common             Models, grid math, category classifier, suggestion engine, backup format (+ JVM tests)
core:designsystem       Andle theme engine (palettes, light/dark, fonts), tokens, shared components & icons
core:data               Room database, repositories, DataStore preferences
platform:android        Android-specific services: app & icon-pack repos, usage stats, notifications, Side Dock service, widget host, permissions, system controls, wallpaper palette, weather, split-screen
feature:home            Home screen, pages, overlays (edit mode, panel, split-screen, recents), status bar, navigation
feature:applibrary      App Library, search, folders, icon loading
feature:settings        Settings shell and all 11 sections
feature:widgets         Smart Stack, built-in widgets, hosted widget, widget picker
feature:notifications   Panel view model and UI
feature:sidedock        Side Dock configuration UI
feature:setup           Setup assistant
```

(Suggested modules such as `feature:search`, `feature:themes`, `feature:navigation` etc. live inside the modules above; `core:database` and `core:datastore` are merged into `core:data`.)

## Build

Requirements: JDK 17+, Android SDK with platform 36, Gradle wrapper 8.14.9 (AGP 8.13.2, Kotlin 2.2.21, Compose BOM 2025.12.01).

```bash
# from the repository root
./gradlew :app:assembleDebug
# APK -> app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the folder in Android Studio (Ladybug or newer) and run the `app` configuration on a device or emulator with API 29+.

### Tests

```bash
./gradlew testDebugUnitTest            # 17 JVM tests: core:common (14) + feature:applibrary (3)
./gradlew connectedDebugAndroidTest    # Compose UI test AndleSwitchRowTest (needs a device/emulator)
```

## First run

1. Launch **Andle OS** and complete the Setup Assistant. On the default-launcher step Android's own Home chooser opens — pick Andle OS.
2. Optional: grant notification access, display over other apps (Side Dock), usage access (suggestions). Each is explained first and can be skipped.
3. Long-press the home screen to edit layout and widgets. Swipe down on the clock/weather header to open the Andle Panel — its Settings tile (and the "Andle Settings" shortcut in the panel) opens Andle Settings. Swipe up to open the App Library.

## License

See [LICENSE](LICENSE).
