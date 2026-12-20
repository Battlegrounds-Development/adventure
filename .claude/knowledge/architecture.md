# Architecture

Line numbers are for `main` as of 2026-12-19. Open PRs that change a part say "after #N".

## Entry point
`AdventurePlugin` (`AdventurePlugin.java`) builds everything in `onEnable` by hand (no DI):
1. `saveDefaultConfig()`, `SettingsProvider` parses `config.yml` into an immutable `AdventureSettings`.
2. Gets core-api services from `BGSApi`: `events()`, `tasks()`, `namespaces()`, `commands()`, `oraxen()`.
3. Managers: `ExtractionManager`, `PDCManager`, `RotationManager`, `ItemLimiterManager`, `BroadcastTask`, `WeatherManager`, `WorldBorderManager`, `PenaltyManager`, `GuiManager`.
4. Commands: `/adventure` (`AdventureCommand`, also registered as `/bgs adventure` via `CommandService.registerSubcommand`, `AdventurePlugin.java:83`) and `/chance` (`ChanceCommand`).
5. Listeners are plain classes that subscribe through core's `EventService` in their constructor: `ExtractionListener`, `JoinListener`, `GuiListener`, `BroadcastListener`, `ItemLimiterListener`.
6. `penaltyManager.startBroadcastTask()` starts the once-per-second broadcast loop; `BGSExpansion` registers placeholders if PlaceholderAPI is present.

`AdventurePlugin.SYSTEM_ID` is the task owner for plugin-wide tasks.

## Settings
- `SettingsProvider` holds the current `AdventureSettings`. **Always read settings through the provider** at use time; `/adventure reload` swaps the object (`updateConfig`). Classes that cached `AdventureSettings` at startup missed reloads (`BroadcastTask` until #14).
- `AdventureSettings` parses everything eagerly in its constructor. Sections: `gui.title`, `rotation.<track>`, `broadcast`, `penalty`, `extraction` (incl. `zones.<world>` list), `weather` (list), `world-border`, `item-limiter`.
- `config.yml` is the only data file. Player and world state lives in **PDC** (see PDCManager), not in files.

## Rotation tracks
- `RotationTrack` (model): a list of `WorldInfo`, `cycle-minutes`, `start-cycle` (ISO instant) and a `TrackGuiConfig`. The current world is `cycleNumber % worlds.size()`, computed from wall-clock time, so all servers/restarts agree.
- `RotationManager` ticks every track once a second (task `SYSTEM_ID:"rotation_tracks"`), maps world id → track, and decides `isEntryOpen` (closed during the last `broadcast.warn-minutes`).
- `BroadcastTask.run()` (every 20 ticks): at `warn-minutes` before the cycle end it broadcasts, sends a title, runs the **next** world's `commands` as console (PlaceholderAPI-expanded) and starts a warning boss bar countdown; at the new cycle it broadcasts `new-map-message`. When the countdown ends it calls `onTimeUp` → `PenaltyManager.applyPenalty(world)`.
- After #14: cycle detection compares cycle numbers between ticks (no skipped rotations under lag), warning tasks are keyed per track, invalid tracks are skipped with a SEVERE log, and `hasBroadcasted` survives reload.

## Penalty (map collapse)
- `PenaltyManager.applyPenalty` gives everyone still in the closed world permanent Wither IV + Blindness II, plays `penalty.sound`, then bumps the world's version in the world PDC (`PDCManager.incrementWorldVersion`).
- `PDCManager`: world version key from `NamespaceService.getMapVersionKey()`, per-player per-world key from `getMapVersionNamespace(world)`. Teleporting in (GUI or `/adventure tp`) stamps the player with the current version.
- `JoinListener`: a player joining a track world with an older version than the world was offline at collapse → penalised on join, then re-stamped.

## Extraction zones
- `ExtractionZone` (model): zone box, portal (gate) box, optional beacon and particle locations, and the cycle state: countdown (`extracting`) → portal open (gate blocks set to air) → down (red beacon glass) → enabled again.
- `ExtractionManager`: zone lookup by location/world; also picks the border target zone for `WorldBorderManager`.
- `ExtractionListener`: on `PlayerMoveEvent` (block changes only, track worlds only) starts the countdown when someone enters an enabled zone, runs the portal and down phases as `TaskService` tasks, boss bars per phase.
- After #16: tasks keyed per zone (`ExtractionZone.getTaskOwner()`), everyone in the zone counts, quit handling, the zone owns the removed gate blocks (`openGate`/`closeGate`), `onDisable` resets every zone, and `ExtractionManager` owns the live zone list so reload can keep busy zones (see Lifecycle).

## Weather
- `WeatherModel`: type, world, min/max duration (seconds), min/max frequency (minutes). `WeatherEffect` interface (`start`/`tick`/`stop`); only `BlizzardWeather` exists (storm, freeze ticks, weakness; heat blocks and fire warm you).
- `WeatherManager` runs one schedule chain per model with `TaskService.delay`: wait a random frequency, start the effect, tick it every 20 ticks, stop after a random duration.
- After #15: each model has its own task owner, `stop()` is actually called, overlapping runs don't cut each other short, invalid entries are skipped.

## World border
`WorldBorderManager` ticks every second (`SYSTEM_ID:"world_border_tracks"`): per track, shrinks the current world's border towards a random extraction zone in pulses, then a final collapse to the zone size during the warning window. `reload()` clears its per-track state.

## GUI
`GuiManager.openAdventureGUI` builds a 36-slot chest: per track a player-head teleport item (track id stored in the item PDC under `NamespaceService.getWorldIdKey()`) and a clock info item, slots from `rotation.<track>.gui`. `GuiListener` cancels clicks in the menu and teleports with `rtp player <name> <world>` (BetterRTP) after the entry and item-limit checks. After #17 the menu is recognised by an `InventoryHolder` and drags are cancelled.

## Item limiter
`ItemLimiterManager` caps item counts per world (`item-limiter.worlds.<world>.<material or oraxen:id>`), drops the excess (pickup, click, drag, join, world change via `ItemLimiterListener`) and blocks entry from the GUI/`/adventure tp` when over a limit. Uses `OraxenService` for Oraxen ids.

## Threading
Everything runs on the main thread: core's `TaskService` tasks and `EventService` handlers are sync. The only async call is `World.getChunkAtAsync` in `ExtractionListener.updateBeaconColor`, whose callback schedules the block change back with `taskService.delay(1, ...)`. No file or network I/O at runtime besides `config.yml` load.

## Lifecycle
- **Enable:** see Entry point. Tasks live in core's scheduler, keyed by `(owner UUID, category)`.
- **Reload** (`/adventure reload` → `AdventurePlugin.reloadPluginConfig`, `AdventurePlugin.java:107`): reload config, swap settings, then `rotationManager.reloadSettings()`, `weatherManager.reload()`, `worldBorderManager.reload()`; after #16 also `extractionManager.reload(zones)`. Rule: never halt gameplay.
  - Weather (after #15): running weather keeps going; each chain reads its model from the current config when it fires; removed models finish their run and stop; new models get a chain.
  - Zones (after #16): idle zones are replaced at once; a zone mid-countdown/portal/down keeps running and the new zones overlapping it take over when its cycle ends; a removed busy zone finishes and then goes.
- **Disable:** on `main`, `onDisable` is empty. After #15 it calls `weatherManager.stopAll()` (clear storm, stop chains); after #16 it calls `extractionManager.resetAll(taskService)` (stop zone tasks, put gates and beacon glass back).
