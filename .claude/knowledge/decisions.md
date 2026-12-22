# Decisions

Settled by the owner (2026-12-19) or confirmed in PRs. Treat as rules; don't re-ask.

## Owner decisions that apply here
- **`/adventure reload` must never halt gameplay.** Running weather, open portals and zones, and timers either pick up the new config without interruption, or keep running and use the new config from their next cycle. A reload never ends running weather early, resets a zone mid-portal, or leaves a gate as air.
- **Plugin disable (server stop) must restore world state:** put portal gates and beacon glass back and stop weather cleanly.
- **`/bgs <sub>` enforces the same permission as the plugin's own command.** `/adventure` itself has no command permission (players open the menu with it); its admin subcommands `reload` and `tp` check `adventure.admin` explicitly in `AdventureCommand`, so they are safe through `/bgs adventure` too. Keep explicit checks on any new admin subcommand.
- Admin subcommands are run only by ops, the console and plugins.
- **Unused config:** remove settings that no code reads rather than wiring them up.
- Vanilla `/team` isn't used on the server, so per-player scoreboards are fine.
- Every fix for a hole needs a test that fails before the fix.

## Behaviours confirmed by PRs
- Rotation announcements, warnings, next-world commands and penalties must not be skipped under lag; each track's warning boss bar runs on its own; reload applies broadcast settings; an invalid track is skipped with a log error instead of stopping every track (#14).
- A blizzard ends with the storm cleared and a "subsides" message; models in several worlds all run; invalid weather entries are skipped with a warning (#15).
- Weather reload: running weather runs its full duration; changed settings apply from each model's next run; removed entries finish their run and stop; new entries are scheduled (#15).
- Several zones can extract at the same time; everyone in the zone when the countdown starts takes part and gets the success message; the extraction is cancelled only when the last of them leaves or logs out (#16).
- Zone reload: a running countdown, open portal or down phase carries on; changed zones apply from that zone's next cycle; a removed zone finishes its cycle and then disappears (#16).
- Dragging items onto the `/adventure` menu does nothing (they used to be lost); the menu is recognised by its holder, not its title (#17).
