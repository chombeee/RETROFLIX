# Set Butang Controller Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Setting → 🎮 Controller lets the user record any controller's buttons/axes once; games then use that mapping.

**Architecture:** Pure-Kotlin `core/PadMapping.kt` holds the mapping model, its text format and the translation (raw key / axis → RetroPad key or stick). `Prefs` stores one mapping string per controller model. A new `settings/ControllerMapActivity` records it; `SettingsActivity` gets a CONTROLLER page; `GameActivity` translates input through the mapping when one exists.

**Tech Stack:** Kotlin, Android Views, LibretroDroid 0.14.0. Tests: `tools/run_core_tests.sh` (JUnit, `core/` only), `tools/typecheck.sh` (whole app against stubs). No git repo: "commit" = tests + typecheck green.

**Spec:** `docs/superpowers/specs/2026-12-10-controller-mapping-design.md`

## Global Constraints
- minSdk 21; all UI text in Bahasa Melayu, same tone as existing Setting rows.
- Model key = `"$vendorId:$productId:$name"`; prefs key `pad_<modelKey>`; exported in profile.txt (prefix `pad_`).
- Axis recorded when |value| ≥ 0.5 relative to its resting value captured at screen start.
- Remote (other device): OK/ENTER/DPAD_CENTER = langkau, BACK = batal.
- Unmapped controllers behave exactly as today.

## Review Focus
- Controller whose triggers rest at -1 (L2/R2 axes) must not be recorded as a press on every step → test `restingTriggerIsNotAPress`.
- Same physical button recorded for two targets (user pressed wrong button) → later wins, earlier binding removed → test `rebindingMovesButton`.
- Mapping string from an older/corrupt profile.txt → parse ignores bad entries, never crashes → test `parseIgnoresGarbage`.
- Controller sending only keyboard/BUTTON_n keys (not seen as gamepad) → with a saved mapping it counts as controller and gets a player port → covered in Task 4 wiring (`Controllers.isController` checks `PadMapping` presence).
- Mapped controller pressing BACK in game: if BACK is mapped it goes to the game; menu still via SELECT+START combo (mapped keys translated before combo check) → test `translatesToStartSelect`.

---

### Task 1: PadMapping model, format and translation

**Files:**
- Create: `app/src/main/java/com/chombb/retroflix/core/PadMapping.kt`
- Test: `app/src/test/java/com/chombb/retroflix/core/PadMappingTest.kt`

**Interfaces:**
- Produces:
  - `enum class PadTarget(val label: String)` — UP, DOWN, LEFT, RIGHT, A, B, X, Y, L1, R1, L2, R2, START, SELECT, LSTICK_LEFT, LSTICK_UP, RSTICK_LEFT, RSTICK_UP (labels in Malay, e.g. "▲ ATAS", "A (kanan)").
  - `sealed class PadInput { data class Key(val code: Int); data class Axis(val axis: Int, val positive: Boolean) }`
  - `class PadMapping(val bindings: Map<PadTarget, PadInput>)` with
    `fun keyTarget(code: Int): PadTarget?`, `fun encode(): String`, `companion fun parse(s: String?): PadMapping?`, `fun with(target, input): PadMapping` (removes `input` from any other target), `companion fun modelKey(vendor: Int, product: Int, name: String): String`.
  - `fun PadMapping.axisState(values: (Int) -> Float): AxisState` where `data class AxisState(val dpadX: Float, val dpadY: Float, val lx: Float, val ly: Float, val rx: Float, val ry: Float, val pressed: Set<PadTarget>)` — dpad and button targets bound to axes become pressed when |v| ≥ 0.5 in the bound direction; stick targets give lx = -value of LSTICK_LEFT axis (sign so pushing "left" = -1), ly likewise for UP.
  - `object AxisCapture { fun pressed(value: Float, rest: Float): Boolean = abs(value - rest) >= 0.5f && abs(value) >= 0.5f }`

- [ ] **Step 1: Failing tests** `encodeParseRoundTrip` (Key and Axis survive), `parseIgnoresGarbage` (`parse("x;;A=k:")` → mapping without bad entries, `parse(null)` → null), `rebindingMovesButton` (`with(A, Key(96)).with(B, Key(96))` → `keyTarget(96) == B`, A unbound), `translatesToStartSelect` (`keyTarget(108) == START`), `axisStickAndDpad` (LSTICK_LEFT=Axis(0,false): value(0)=-1 → lx=-1; UP=Axis(16,false): value(16)=-1 → dpadY=-1), `restingTriggerIsNotAPress` (`AxisCapture.pressed(-1f, rest=-1f) == false`, `pressed(1f, -1f) == true`).
- [ ] **Step 2:** `bash tools/run_core_tests.sh` → compile FAIL (PadMapping missing).
- [ ] **Step 3:** Implement. Format: `TARGET=k:CODE` or `TARGET=a:AXIS:+|-`, joined by `;`.
- [ ] **Step 4:** `bash tools/run_core_tests.sh` → OK.

### Task 2: Prefs storage and profile export

**Files:** Modify `app/src/main/java/com/chombb/retroflix/settings/Prefs.kt`

**Interfaces:**
- Consumes: `PadMapping.parse/encode/modelKey`.
- Produces: `fun padMapping(modelKey: String): PadMapping?`, `fun setPadMapping(modelKey: String, m: PadMapping?)` (null removes), `fun clearPadMappings()`, `fun padMappedModels(): Set<String>`. `exportProfile`/`importProfile` include keys starting `pad_`.

- [ ] **Step 1:** Implement; `bash tools/typecheck.sh` → no errors.

### Task 3: Recording screen + Setting page

**Files:**
- Create: `app/src/main/java/com/chombb/retroflix/settings/ControllerMapActivity.kt`
- Modify: `SettingsActivity.kt` (Page `CONTROLLER("Controller", "🎮")`, row on MAIN page after DISPLAY, page lists connected controllers via `InputDevice.getDeviceIds()` filtered by `Controllers.isController` or a saved mapping, value "Diset ✓"/"Belum", OK → ControllerMapActivity with extra device id; row "Set controller lain…" (device unknown: first screen waits for any non-remote press); row "Reset semua ke asal" → `clearPadMappings()`).
- Modify: `AndroidManifest.xml` (register activity, same theme as SettingsActivity), `tools/typecheck/gen_stubs.py` as needed.

**Interfaces:** Consumes Task 1 & 2. Steps state machine: WAIT_DEVICE → targets in `PadTarget.values()` order → DONE (save, toast "Controller disimpan", finish).

- [ ] **Step 1:** Implement: big centered TextView "Tekan butang untuk: <label>  (n / N)", hint line "OK di remote = langkau · BACK di remote = batal". `dispatchKeyEvent` (ACTION_DOWN, repeat 0): event from target device → record `Key(code)`; from another device → OK skip / BACK cancel. `dispatchGenericMotionEvent` from target device: on first event store resting values for all axes in `device.motionRanges`; record first axis where `AxisCapture.pressed`, then wait until all axes back near rest before next step (no double-capture).
- [ ] **Step 2:** `bash tools/typecheck.sh` → no errors; `bash tools/run_core_tests.sh` → OK.

### Task 4: Use mapping in games

**Files:** Modify `play/Controllers.kt`, `play/GameActivity.kt`.

**Interfaces:** Consumes Task 1 & 2. `Controllers.mappingFor(device: InputDevice?): PadMapping?` (cached per device id, loaded via `Prefs`); `isController` returns true when a mapping exists.

- [ ] **Step 1:** In `dispatchKeyEvent`: if mapping exists for `event.device`, translate `keyTarget(code)` to the RetroPad keycode (same A/B/X/Y convention as `retroKey` output), update select/start combo flags from the translated key, send on `buttonPort`, return true; unmapped keys from a mapped device are swallowed except BACK/MODE (menu). In `dispatchGenericMotionEvent`: if mapping exists use `axisState` for dpad/sticks and send press/release for button targets on change; else current code.
- [ ] **Step 2:** typecheck + core tests green; bump version to 0.8.11 (versionCode 29), add release note line.
