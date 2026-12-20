# Gotchas

Line numbers are for `main` as of 2026-12-19 unless a PR is named.

## core-api tasks
- **Task keys are `(owner UUID, category)` and a new subscribe with the same key replaces the old task.** Shared keys caused real bugs: the extraction portal/down tasks (`ExtractionListener.java:213,241`, fixed in #16), the warning boss bar per track (`BroadcastTask.java:141`, fixed in #14), weather per type (`WeatherManager.java:68`, fixed in #15). Key per zone / track / model.
- **`stopTask(owner, category)` matches by prefix**, so pick category names that aren't prefixes of each other (`ExtractionZone.TASK_*` after #16).
- `TaskService.delay(0, ...)` schedules for the current tick, which core never polls again: the task never runs. A weather frequency of 0 silently stopped weather for good (clamped in #15).
- Tasks live in **core's** scheduler, not adventure's. Core doesn't cancel them when adventure disables (no `PluginDisableEvent` handling in core's `TaskRegistry`); stop them yourself in `onDisable`.
- A task that throws every tick is eventually purged by core. One bad track (`cycle-minutes: 0` → division by zero, `RotationTrack.java:47`) stopped rotation for all tracks until #14.

## Config parsing (`AdventureSettings`)
- **Missing keys aren't defaulted for most sections.** `getString` without a default returns null, and the code uses the value directly:
  - `extraction.message.*` null → NPE at `ExtractionListener.java:111` (`rawStartMsg.replace`) when a zone starts.
  - `penalty.sound` null → NPE at `PenaltyManager.java:48` (`soundName.toLowerCase()`; the `try` only catches `IllegalArgumentException`).
  - `rotation.<track>.start-cycle` missing/invalid → `Instant.parse` throws at `AdventureSettings.java:93` and the whole enable/reload fails (skipped with a log after #14).
  - A world entry without `lore` → NPE in `colorList` (`AdventureSettings.java:267`).
  - Weather entries used raw `(int)` casts (`AdventureSettings.java:191-200`): a missing key or `20.0` threw (fixed in #15).
- **`TrackGuiConfig` assumes the `gui` section exists**: `TrackGuiConfig.java:18` calls `sec.getInt` on the result of `trackSec.getConfigurationSection("gui")` (`AdventureSettings.java:97`), so a track without `gui:` throws NPE and fails enable/reload.
- `world-border.*`, `item-limiter.*` and `broadcast.entry-closed-message` have defaults; use that pattern for new keys.
- Unused keys today: `extraction.alert.particles`, `extraction.alert.fireworks`, `extraction.alert.location.*` are parsed (`AdventureSettings.java:175-183`) but nothing reads them. Owner rule: remove unused config.

## Penalty and PDC
- **`PenaltyManager.java:68` passes `Bukkit.getWorld(closedWorldName)` straight to `incrementWorldVersion`.** If the world is unloaded (or renamed), that's an NPE in `PDCManager.getWorldVersion` (`PDCManager.java:29`), and players who logged out are never penalised on rejoin. Null-check before bumping.
- The player version is only stamped on teleport via GUI or `/adventure tp` and on first join to a world (`PDCManager.isPlayerOutdated` marks first-timers). Players who reach a track world another way are stamped on their next join.

## Rotation and broadcasts
- **Warning boss bar titles are hard-coded English with § codes** (`BroadcastTask.java:129,152,156,160`), as are the portal/down bar titles and the "open again" message (`ExtractionListener.java:199,228,246,250,257`) and the join penalty message (`JoinListener.java:38`). They don't come from `config.yml`.
- `BroadcastTask` cached `AdventureSettings` from enable (`BroadcastTask.java:27`), so reload didn't apply broadcast settings until #14. Don't cache settings.
- `RotationManager.reloadSettings()` re-creates every `RotationTrack`, which resets per-track runtime state (`hasBroadcasted`, warning boss bar). #14 carries `hasBroadcasted` over; anything new stored on a track must be carried over too.
- The world rotation is computed from wall-clock time and `start-cycle`; there is no stored "current world".

## Extraction zones
- `AdventureSettings` builds new `ExtractionZone` objects on every reload. On `main`, old zones' tasks kept running against objects nobody could see, and a new zone over an open gate saved **air** as the gate's original blocks (fixed in #16 by keeping busy zones until their cycle ends).
- `BossBar.setProgress` throws for values outside 0..1. A countdown that divides by a config value read live goes above 1 after a reload shortens it (the extraction countdown keeps its start value after #16).
- `ExtractionListener.shouldProcessMove` only passes block changes in worlds that belong to a track: zones in other worlds never trigger.
- `ExtractionZone.getReopenSeconds()`/`getOpenSeconds()` are hard-coded and unused; the real values are `extraction.portal-open-seconds` / `down-seconds`.

## GUI
- On `main` the menu is matched **by title** (`GuiListener.java:36-37`) and drags aren't cancelled, so items dragged in are lost. Fixed by an `InventoryHolder` in #17. Core's `EventService` doesn't forward `InventoryDragEvent`, so #17 uses a plain Bukkit listener for it.
- The closed-entry name is made by swapping `&a`/`&b`/`&e` for `&c` in the configured name (`GuiManager.java:57`); other colour codes stay.

## Tests
- `AdventurePlugin.onEnable` needs BGSCore (`BGSApi`), so MockBukkit can't load the plugin. Test managers directly with fake `TaskService`/`EventService` (see `FakeTaskService` after #15/#16) and `new SettingsProvider(AdventureSettings)` (after #16) built from the bundled `config.yml`.
