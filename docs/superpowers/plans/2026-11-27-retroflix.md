# RetroFlix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Android TV frontend app with an ARTFLIX-style UI that reads Skraper/Batocera ROM folders and launches installed emulators.

**Architecture:** Pure-Kotlin `core` package (no Android imports: models, gamelist parsing, ROM scanning, cache, emulator launch specs) unit-tested with JUnit on the JVM. A thin Android layer (one browse Activity reused for system + game modes, Settings, folder picker) uses Views + RecyclerView, Glide and optional Media3 video.

**Tech Stack:** Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, minSdk 21, compileSdk/targetSdk 34, AndroidX RecyclerView, Glide 4.16, Media3 ExoPlayer 1.4.1, JUnit 4.13.2.

**Spec:** `docs/superpowers/specs/2026-11-27-retroflix-design.md`

## Global Constraints
- Package `com.chombb.retroflix`; app name "RetroFlix".
- minSdk 21; must run smoothly on Mi Box 3 (Android 9, 2GB).
- Focused list item: scale 1.3 set instantly, no animator, no marquee; unfocused alpha 0.6.
- Background/info update debounce: 150 ms after selection stops.
- Video background: optional, default off; starts ~1000 ms after selection stops.
- On launch: release video + Glide memory before `startActivity`; no loading screen.
- Storage via direct file paths (no SAF). Android 11+: `MANAGE_EXTERNAL_STORAGE`, with ADB fallback text `adb shell appops set com.chombb.retroflix MANAGE_EXTERNAL_STORAGE allow`.
- No PS2, no scraper, no favorites/search in v1.
- Build on Windows with the user's cmd template; deliver `assembleRelease`.

## Review Focus
1. ROM present but no `gamelist.xml` / no entry → game still listed, name from filename, text logo.
2. `gamelist.xml` media paths absolute, `./`-relative, or pointing at missing files → no crash, fallback used.
3. `gamelist.xml` malformed or containing `&` entities / BOM → parser returns what it can, never throws.
4. Emulator not installed or intent rejected → message shown, app stays on the game.
5. USB removed / root folder missing at startup → falls back to Settings with message, no crash.

---

### Task 1: Project scaffold + core models + system catalog
**Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/*`, `gradlew*`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/chombb/retroflix/core/Models.kt`, `core/Systems.kt`
**Produces:**
- `data class Game(romPath: String, name: String, desc: String, year: String, developer: String, genre: String, marquee: String?, fanart: String?, image: String?, video: String?)`
- `data class SystemEntry(id: String, games: List<Game>)`
- `data class SystemDef(id: String, extensions: Set<String>, emulators: List<EmulatorDef>)`
- `object Systems { val all: List<SystemDef>; fun byId(id: String): SystemDef? }` — order = display order.

### Task 2: Gamelist parser
**Files:** `core/GamelistParser.kt`, test `app/src/test/.../GamelistParserTest.kt`
**Produces:** `object GamelistParser { fun parse(xml: File, systemDir: File): Map<String, Game> }` keyed by absolute canonical ROM path.
- Tests: relative `./media/x.png` resolves against `systemDir`; absolute path kept; missing media file → null; `<hidden>true</hidden>` skipped; `releasedate` `19910821T000000` → year `1991`; malformed XML → empty map; `&amp;` decoded.

### Task 3: ROM scanner
**Files:** `core/RomScanner.kt`, test `RomScannerTest.kt`
**Consumes:** Task 1, 2. **Produces:** `object RomScanner { fun scan(root: File): List<SystemEntry> }`
- Tests: only known system folders with ≥1 ROM returned, in `Systems.all` order; extension filter case-insensitive; ROM without gamelist entry → name = filename without extension; games sorted by name (case-insensitive); gamelist entry whose ROM file is missing → excluded; `.m3u` in psx hides the `.cue` it lists? (no — v1 keeps it simple: list all matching files).

### Task 4: Library cache
**Files:** `core/LibraryCache.kt`, test `LibraryCacheTest.kt`
**Produces:** `object LibraryCache { fun write(file: File, signature: String, systems: List<SystemEntry>); fun read(file: File): Pair<String, List<SystemEntry>>?; fun signature(root: File): String }`
- Signature = root path + each system folder's name/lastModified + gamelist.xml lastModified/length.
- Tests: round-trip equal (incl. nulls, tabs/newlines in desc); corrupt file → null; signature changes when gamelist touched.

### Task 5: Emulator launch specs
**Files:** `core/Emulators.kt`, test `EmulatorsTest.kt`
**Produces:** `data class EmulatorDef(id, label, pkg, cls, action: String?, dataMode: DataMode, extras: Map<String,String>)`, `enum DataMode { NONE, CONTENT_URI }`, `data class LaunchSpec(pkg, cls, action, useContentUri: Boolean, extras: Map<String,String>)`, `fun EmulatorDef.toLaunchSpec(romPath: String): LaunchSpec` replacing `{rom}` in extras; `{romuri}` left for Android layer.
- Tests: RetroArch extras contain ROM path and core path; DuckStation `bootPath` = rom; EmuEx uses VIEW + content URI.

### Task 6: ARTFLIX asset import
**Files:** `tools/import_artflix.py`, generated `app/src/main/assets/sys/<id>/bg.webp`, `logo.webp`, generated `core/SystemInfo.kt` (`object SystemInfo { fun of(id): Info? }`, `data class Info(name, year, maker, desc)`), fonts copied to `app/src/main/res/font/`.
- Verify: every `Systems.all` id has bg+logo+info; total asset size printed (< 15 MB).

### Task 7: Android browse UI
**Files:** `MainActivity.kt`, `ui/BrowseController.kt`, `ui/LogoAdapter.kt`, `ui/Images.kt`, `ui/VideoBg.kt`, `res/layout/activity_main.xml`, `res/layout/item_logo.xml`, `res/values/*`.
- One activity, modes SYSTEMS/GAMES; manual D-pad handling (UP/DOWN, L1/R1 = ±5, A/ENTER/CENTER = enter/launch, B/BACK = back / double-back exit, MENU/START = settings).
- Loads cache instantly, rescans on background thread, swaps list if signature changed.

### Task 8: Launcher + memory release
**Files:** `launch/GameLauncher.kt`, `res/xml/file_paths.xml`, manifest FileProvider + `<queries>`.
- `fun launch(activity, system: SystemDef, game: Game, prefs): Boolean` — picks preferred installed emulator, builds intent, releases memory, starts; Toast on failure.

### Task 9: Settings + folder picker + permissions
**Files:** `settings/SettingsActivity.kt`, `settings/FolderPickerActivity.kt`, `settings/Prefs.kt`, `settings/StoragePermission.kt`, layouts.
- Rows: ROM folder, Video background on/off, Emulator per system (cycles installed candidates), Rescan, About.

### Task 10: Build docs + final verification
- `README.md` (Malay) with Windows cmd build template, Skraper settings (Batocera format, media: marquee/wheel, fanart, screenshot, video), folder layout, ADB permission command.
- Run all JVM tests; static review of Android code for API-21 compatibility.
