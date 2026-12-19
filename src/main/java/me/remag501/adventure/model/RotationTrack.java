package me.remag501.adventure.model;

import org.bukkit.boss.BossBar;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public final class RotationTrack {

    private final String id; // e.g. "rotation-1"
    private final List<WorldInfo> worlds;
    private final int cycleMinutes;
    private final Instant startCycle;
    private final TrackGuiConfig gui;
    private final Clock clock;

    // Cached state (updated once per second)
    private long secondsUntilNextCycle;
    private long cycleNumber;
    private boolean newCycle;
    private boolean hasBroadcasted = false;

    private BossBar warningBossBar;


    public RotationTrack(String id,
                         List<WorldInfo> worlds,
                         int cycleMinutes,
                         Instant startCycle,
                         TrackGuiConfig gui) {
        this(id, worlds, cycleMinutes, startCycle, gui, Clock.systemUTC());
    }

    RotationTrack(String id,
                  List<WorldInfo> worlds,
                  int cycleMinutes,
                  Instant startCycle,
                  TrackGuiConfig gui,
                  Clock clock) {
        if (cycleMinutes <= 0) {
            throw new IllegalArgumentException("cycle-minutes must be greater than 0 for track " + id);
        }
        if (worlds == null || worlds.isEmpty()) {
            throw new IllegalArgumentException("track " + id + " has no worlds");
        }
        this.id = id;
        this.worlds = worlds;
        this.cycleMinutes = cycleMinutes;
        this.startCycle = startCycle;
        this.gui = gui;
        this.clock = clock;
        this.cycleNumber = cycleNumberAt(clock.instant());
        recalculate();
        // A freshly loaded track has not seen a rotation yet.
        this.newCycle = false;
    }

    public void tick() {
        recalculate();
    }

    /**
     * Updates the cached countdown. {@link #isNewCycle()} is true for exactly one tick after
     * the cycle number changes, even if the ticker skipped the boundary second (lag, uneven
     * tick spacing), so the "new map" logic can no longer be missed.
     */
    private void recalculate() {
        Instant now = clock.instant();
        long cycleSeconds = cycleSeconds();
        long secondsIntoCycle = Math.floorMod(secondsSinceStart(now), cycleSeconds);
        this.secondsUntilNextCycle = cycleSeconds - secondsIntoCycle;

        long current = cycleNumberAt(now);
        this.newCycle = current != cycleNumber;
        this.cycleNumber = current;
    }

    private long cycleSeconds() {
        return cycleMinutes * 60L;
    }

    private long secondsSinceStart(Instant now) {
        return Duration.between(startCycle, now).getSeconds();
    }

    private long cycleNumberAt(Instant now) {
        return Math.floorDiv(secondsSinceStart(now), cycleSeconds());
    }

    public long getSecondsUntilNextCycle() {
        return secondsUntilNextCycle;
    }

    public long getMinutesUntilNextCycle() {
        return secondsUntilNextCycle / 60;
    }

    public boolean isNewCycle() {
        return newCycle;
    }

    public int getCurrentWorldIndex() {
        return (int) Math.floorMod(cycleNumberAt(clock.instant()), (long) worlds.size());
    }

    public WorldInfo getCurrentWorld() {
        return worlds.get(getCurrentWorldIndex());
    }

    public WorldInfo getNextWorld() {
        return worlds.get((getCurrentWorldIndex() + 1) % worlds.size());
    }

    public List<WorldInfo> getWorlds() {
        return worlds;
    }

    public boolean containsWorld(String worldId) {
        return worlds.stream().anyMatch(w -> w.getId().equals(worldId));
    }

    public String getId() {
        return id;
    }

    public TrackGuiConfig getGui() {
        return gui;
    }

    public void setNewCycle(boolean newCycle) {
        this.newCycle = newCycle;
    }

    public boolean isHasBroadcasted() {
        return hasBroadcasted;
    }

    public void setHasBroadcasted(boolean hasBroadcasted) {
        this.hasBroadcasted = hasBroadcasted;
    }

    public BossBar getWarningBossBar() {
        return warningBossBar;
    }

    public void setWarningBossBar(BossBar warningBossBar) {
        this.warningBossBar = warningBossBar;
    }


}

