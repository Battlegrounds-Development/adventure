package me.remag501.adventure.model;

import me.remag501.core.api.task.TaskService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ExtractionZone {

    /** Task categories, all owned by {@link #getTaskOwner()}. None is a prefix of another. */
    public static final String TASK_COUNTDOWN = "extract_countdown";
    public static final String TASK_PORTAL = "portal_open";
    public static final String TASK_DOWN = "zone_down";

    /**
     * Owner id for this zone's tasks. Keying tasks by the zone (not by the player who started
     * the extraction, or one shared system id) stops one zone's task replacing another's.
     */
    private final UUID taskOwner = UUID.randomUUID();

    private final String world;
    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;

    private final int portalMinX, portalMinY, portalMinZ;
    private final int portalMaxX, portalMaxY, portalMaxZ;

    private final Location beaconLoc;
    private final Location particleLoc;

    private boolean enabled;
    private boolean portalOpen;

    // --- ZONE STATE FIELDS ---
    private BossBar extractionBossBar;
    private boolean extracting;
    // Players currently in the zone during countdown
    private final Set<UUID> extractingPlayers = new HashSet<>();

    // BossBar used during the "Portal Open" period (NEW)
    private BossBar portalBossBar;

    // BossBar used during the "Zone Down" period (for visibility fix)
    private BossBar cooldownBossBar;

    // Gate blocks removed while the portal is open, with their original type.
    private final Map<Location, Material> removedGateBlocks = new LinkedHashMap<>();

    // Original Constructor
    public ExtractionZone(String world, int[] min, int[] max, int[] portalMin, int[] portalMax,
                          List<Double> beaconLoc, List<Double> particleLoc) {

        this.world = world;

        // Main zone
        this.minX = Math.min(min[0], max[0]);
        this.minY = Math.min(min[1], max[1]);
        this.minZ = Math.min(min[2], max[2]);
        this.maxX = Math.max(min[0], max[0]);
        this.maxY = Math.max(min[1], max[1]);
        this.maxZ = Math.max(min[2], max[2]);

        // Portal bounds
        this.portalMinX = Math.min(portalMin[0], portalMax[0]);
        this.portalMinY = Math.min(portalMin[1], portalMax[1]);
        this.portalMinZ = Math.min(portalMin[2], portalMax[2]);
        this.portalMaxX = Math.max(portalMin[0], portalMax[0]);
        this.portalMaxY = Math.max(portalMin[1], portalMax[1]);
        this.portalMaxZ = Math.max(portalMin[2], portalMax[2]);

        // Beacon location
        this.beaconLoc = beaconLoc != null && beaconLoc.size() == 3
                ? new Location(Bukkit.getWorld(world), beaconLoc.get(0), beaconLoc.get(1), beaconLoc.get(2))
                : null;

        // Particle location
        this.particleLoc = particleLoc != null && particleLoc.size() == 3
                ? new Location(Bukkit.getWorld(world), particleLoc.get(0), particleLoc.get(1), particleLoc.get(2))
                : null;

        enabled = true;
    }

    // --- GETTERS/SETTERS FOR STATE ---

    /** Checks if the extraction timer is currently running. */
    public boolean isExtracting() {
        return extracting;
    }

    public UUID getTaskOwner() {
        return taskOwner;
    }

    /** Checks if the zone is currently in the disabled cooldown phase. */
    public boolean isDown() {
        return !enabled && !portalOpen;
    }

    public BossBar getExtractionBossBar() {
        return extractionBossBar;
    }

    // NEW: Getter for the Portal BossBar
    public BossBar getPortalBossBar() {
        return portalBossBar;
    }

    // NEW: Setter for the Portal BossBar
    public void setPortalBossBar(BossBar portalBossBar) {
        this.portalBossBar = portalBossBar;
    }

    public BossBar getCooldownBossBar() {
        return cooldownBossBar;
    }

    /** Checks if there are any players currently in the extraction zone. */
    public boolean isEmpty() {
        return extractingPlayers.isEmpty();
    }

    /** Returns the UUIDs of players currently standing in the extraction zone. */
    public Set<UUID> getExtractingPlayers() {
        return extractingPlayers;
    }

    // --- METHODS FOR STATE MANAGEMENT ---

    /** Initializes the extraction state for the zone with everyone standing in it. */
    public void startExtraction(BossBar bar, Iterable<Player> playersInZone) {
        this.extractionBossBar = bar;
        this.extracting = true;
        for (Player player : playersInZone) {
            addExtractingPlayer(player);
        }
    }

    /** Adds a player to the tracking set. */
    public void addExtractingPlayer(Player player) {
        extractingPlayers.add(player.getUniqueId());
    }

    /** Removes a player from the tracking set. */
    public void removeExtractingPlayer(Player player) {
        extractingPlayers.remove(player.getUniqueId());
        // BossBar removal is not needed here as the bar is global to the world.
    }

    /** Cleans up and resets the active extraction state. */
    public void cancelExtraction(TaskService taskService) {
        if (extracting) {
            taskService.stopTask(taskOwner, TASK_COUNTDOWN);
            extracting = false;
        }
        if (extractionBossBar != null) {
            extractionBossBar.removeAll();
            extractionBossBar = null;
        }
        extractingPlayers.clear();
    }

    /** Sets the active cooldown state and BossBar. */
    public void setCooldownState(BossBar bar) {
        this.cooldownBossBar = bar;
    }

    /** Cleans up and resets the cooldown state, re-enabling the zone. */
    public void endCooldown() {
        if (cooldownBossBar != null) {
            cooldownBossBar.removeAll();
        }
        cooldownBossBar = null;
        this.enabled = true; // Zone is now truly ready
    }

    /** Removes the portal gate blocks, remembering what was there. */
    public void openGate() {
        if (!removedGateBlocks.isEmpty()) {
            return; // already open; saving again would record AIR as the original
        }
        for (Location loc : getPortalGateBlocks()) {
            removedGateBlocks.put(loc, loc.getBlock().getType());
            loc.getBlock().setType(Material.AIR);
        }
    }

    /** Puts back the gate blocks removed by {@link #openGate()}. */
    public void closeGate() {
        for (Map.Entry<Location, Material> entry : removedGateBlocks.entrySet()) {
            entry.getKey().getBlock().setType(entry.getValue());
        }
        removedGateBlocks.clear();
    }

    public boolean isGateOpen() {
        return !removedGateBlocks.isEmpty();
    }

    /**
     * Stops every task of this zone, hides its boss bars, puts the gate back and re-enables it.
     * Used on plugin disable so a server stop never leaves a gate as air. A reload does not
     * call this: it lets the cycle finish (see ExtractionManager#reload).
     */
    public void reset(TaskService taskService) {
        if (!enabled || portalOpen) {
            // The beacon glass was turned to air/red for the portal/down phase.
            setBeaconGlass(Material.LIME_STAINED_GLASS);
        }
        cancelExtraction(taskService);
        taskService.stopTask(taskOwner, TASK_PORTAL);
        taskService.stopTask(taskOwner, TASK_DOWN);
        closeGate();
        setPortalOpen(false);
        endCooldown();
    }

    private void setBeaconGlass(Material glass) {
        if (beaconLoc == null || beaconLoc.getWorld() == null) {
            return;
        }
        beaconLoc.clone().add(0, 1, 0).getBlock().setType(glass, false);
        beaconLoc.clone().add(0, 2, 0).getBlock().setType(glass, false);
    }

    /**
     * True while the zone is in any phase of an extraction cycle: countdown, portal open,
     * or down. A reload keeps a busy zone (and its running tasks) until the cycle ends.
     */
    public boolean isBusy() {
        return extracting || portalOpen || !enabled || isGateOpen();
    }

    /**
     * True if the two zones are in the same world and their areas (zone or portal) touch.
     * Two overlapping zone objects must never run at once: the second one's openGate would
     * save the first one's open (air) gate as its original blocks.
     */
    public boolean overlaps(ExtractionZone other) {
        if (!world.equals(other.world)) {
            return false;
        }
        int[] a = outerBounds();
        int[] b = other.outerBounds();
        return a[0] <= b[3] && b[0] <= a[3]
                && a[1] <= b[4] && b[1] <= a[4]
                && a[2] <= b[5] && b[2] <= a[5];
    }

    /** minX, minY, minZ, maxX, maxY, maxZ of the zone and its portal together. */
    private int[] outerBounds() {
        return new int[]{
                Math.min(minX, portalMinX), Math.min(minY, portalMinY), Math.min(minZ, portalMinZ),
                Math.max(maxX, portalMaxX), Math.max(maxY, portalMaxY), Math.max(maxZ, portalMaxZ)
        };
    }

    // --- EXISTING METHODS ---

    public boolean isPortalOpen() {
        return portalOpen;
    }

    public void setPortalOpen(boolean portalOpen) {
        this.portalOpen = portalOpen;
        // Clean up the portal boss bar when the portal closes
        if (!portalOpen && portalBossBar != null) {
            portalBossBar.removeAll();
            portalBossBar = null;
        }
    }

    public boolean contains(Location loc) {
        if (!loc.getWorld().getName().equals(world)) return false;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        return x >= minX && x <= maxX &&
                y >= minY && y <= maxY &&
                z >= minZ && z <= maxZ;
    }

    public boolean inPortal(Location loc) {
        if (!loc.getWorld().getName().equals(world)) return false;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        return x >= portalMinX && x <= portalMaxX &&
                y >= portalMinY && y <= portalMaxY &&
                z >= portalMinZ && z <= portalMaxZ;
    }

    public Location getBeaconLoc() {
        return beaconLoc;
    }

    public Location getParticleLoc() {
        return particleLoc;
    }

    public String getWorld() {
        return world;
    }

    public int getMinX() {
        return minX;
    }

    public int getMaxX() {
        return maxX;
    }

    public int getMinZ() {
        return minZ;
    }

    public int getMaxZ() {
        return maxZ;
    }

    public Location getCenterLocation() {
        World w = Bukkit.getWorld(world);
        if (w == null) return null;

        double centerX = (minX + maxX) / 2.0;
        double centerY = (minY + maxY) / 2.0;
        double centerZ = (minZ + maxZ) / 2.0;
        return new Location(w, centerX, centerY, centerZ);
    }

    public List<Location> getPortalGateBlocks() {
        List<Location> blocks = new ArrayList<>();
        World w = Bukkit.getWorld(world);
        if (w == null) return blocks;

        for (int x = portalMinX; x <= portalMaxX; x++) {
            for (int y = portalMinY; y <= portalMaxY; y++) {
                for (int z = portalMinZ; z <= portalMaxZ; z++) {
                    blocks.add(new Location(w, x, y, z));
                }
            }
        }
        return blocks;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getReopenSeconds() {
        return 179;
    }

    public int getOpenSeconds() {
        return 11;
    }
}
