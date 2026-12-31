# Recents lag: notes (2026-12-27, updated 2026-12-31)

Status: cause found and fixed. With the fix, Recents with Smart Island on matches it off (table below). The
temporary diagnostics (WriteProbe, the profileable manifest line) are removed. Still open: the unit tests.

## Cause: the island recomposed every frame, forever

The island's overlay window drew at a steady 60 fps even when it showed nothing: an empty black pill on the home
screen, or inside Settings (`dumpsys gfxinfo <pkg>`: 300+ frames every 5 s, 605 frames in 10 s). Each frame cost
about 11 ms on the island's main thread, about 6.5 ms of it in Compose recomposition (framestats: AnimationStart to
PerformTraversalsStart). simpleperf on a profileable release build: the main thread was busy about 76% of the time,
and about 64% of all samples were under Compose's frame callback. The hottest app method was `IslandOverlayView`
itself (R8 name `x61.c`), the root composable, recomposing from its own restart lambda.

That is constant CPU (and GPU and SurfaceFlinger) work on a Snapdragon 678 at 60 Hz. When Recents opens, the
launcher has to compete with it, and its frames slip.

Mechanism (a self-sustaining write/read loop):

1. `rememberIslandWiring` (ui/IslandActions.kt) stores `IslandActions` and `IslandViewState` in
   `rememberUpdatedState` holders, and the root writes new instances into them on every composition. Both were plain
   classes (identity equality), and `IslandActions` holds lambdas that are new each time, so every write counted
   as a change.
2. Some code read those holders **while composing**, not inside a callback, which subscribed the root composition
   to them:
   - `IslandOverlayView.kt`, `PulseOverCardPill(onHold = wiring.actions.pulse.touch)`, from upstream commit
     77987f7 "Island layout rework p2"
   - `IslandPillSurface.kt:119` and `shellShadow()` at `:292` read `wiring.view.expanded` while the root builds
     its modifier chain
3. So each composition wrote a "changed" value into a state it had read, which invalidated it for the next frame,
   and so on. The snapshot write probe showed no outside writer at all (no animation, no timer), only these
   holders being rewritten every frame (`IslandLayout`, `IslandSecondary`, `IslandActions`, `IslandViewState`, a
   lambda in `OverlayTouchLayers`). The layout and draw lambdas that read `layoutState` and `wiring.view` were
   redone every frame too, but they only follow the recomposition; they don't start it.

## Fix

- `ui/IslandOverlayView.kt`: `onHold = onPulseTouch` (the composable's own parameter, the same value) instead of
  `wiring.actions.pulse.touch`.
- `ui/IslandActions.kt`: `IslandViewState` is now a `data class`, so `rememberUpdatedState` (structural equality)
  skips the write when nothing changed. This covers every composition-time read of `wiring.view`, including ones
  in modes I didn't exercise (landscape edge layout, `EdgeCompanions.kt` `SiblingPickerLines`, and so on). All of
  its fields already have value equality: `SmartIslandSettings` and `IslandNotification` are data classes,
  `CardDepth` is an enum, and `MediaExpansion` is `remember`ed in `OverlayIsland.kt`. A KDoc on `IslandWiring` now
  says to read `wiring.actions` only in callbacks.

Result with the clean release build: the island draws **0 frames in 5 s at idle** (was about 300), and 41 frames
during a Recents opening (was 193).

## Measurements (release build, portrait, launcher `com.android.launcher3`)

Benchmark: script `recents_bench.sh` (it was in the session scratchpad; the recipe is below). 10 rounds of: open
Settings, `dumpsys gfxinfo com.android.launcher3 reset`, `KEYCODE_APP_SWITCH`, wait 2.5 s, dump, Home.

| Run | Frames | Janky | Avg p90 | Avg p99 |
|---|---|---|---|---|
| Smart Island not installed (phone was in **landscape**, not comparable) | 397 | 12.8% | 34.3 ms | 46.6 ms |
| Smart Island ON, before the fix (portrait) | 394 | 17.0% | 45.5 ms | 55.9 ms |
| Accessibility service OFF (portrait) | 391 | 12.5% | 36.4 ms | 48.5 ms |
| Smart Island ON, **after the fix**, run 1 (2026-12-31) | 390 | 7.4% | 18.4 ms | 36.2 ms |
| Accessibility service OFF, run 1 (2026-12-31) | 387 | 6.2% | 19.4 ms | 35.1 ms |
| Smart Island ON, **after the fix**, run 2 (2026-12-31) | 385 | 4.4% | 14.1 ms | 33.0 ms |
| Accessibility service OFF, run 2 (2026-12-31) | 393 | 6.6% | 19.5 ms | 36.1 ms |

The launcher misses frames even with nothing running, so the target is "ON matches OFF", not 0. Compare within a
day: OFF itself went from 12.5% janky (Dec 27) to about 6.4% (Dec 31) with the app unchanged. After the fix ON
averaged 5.9% janky against OFF 6.4%, and had the lower p90 in both pairs.

## Left to do

1. Run the unit tests (`./gradlew :app:testDebugUnitTest`) and check that they pass before pushing.
2. Optional: check the idle frame count in other states (a notification on the island, expanded card, landscape)
   for the same loop with other holders. `IslandViewState` equality already covers composition-time reads of
   `wiring.view`. A composition-time read of `wiring.actions` anywhere would bring the loop back (see the KDoc on
   `IslandWiring`).
3. Optional, only if a gap shows up again: the window-list refreshes in `refreshWindowsNow` (the settle scans at
   400 and 1100 ms and the trailing refresh) don't check the launcher-quiet window during Recents.

## How it was found (for next time)

- `dumpsys gfxinfo <pkg>` and `dumpsys gfxinfo <pkg> framestats`: frame counts and phases of the island window.
- A temporary `<profileable android:shell="true" />` build, then `simpleperf record --app <pkg> -e cpu-clock -g`
  and `simpleperf report --children` on the phone. Map R8 names with `app/build/outputs/mapping/release/mapping.txt`.
- A temporary `Snapshot.registerApplyObserver` / `registerGlobalWriteObserver` probe, plus read counting on the
  wiring holders. Stacks were retraced with R8's Retrace (`java -cp r8-<ver>.jar com.android.tools.r8.retrace.Retrace`).
