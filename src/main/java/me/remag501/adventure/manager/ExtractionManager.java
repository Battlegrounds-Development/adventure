package me.remag501.adventure.manager;

import me.remag501.adventure.model.ExtractionZone;
import me.remag501.adventure.setting.SettingsProvider;
import me.remag501.core.api.task.TaskService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class ExtractionManager {

    /** Zones players can use right now, by world. Includes busy zones kept over a reload. */
    private Map<String, List<ExtractionZone>> zones = new HashMap<>();

    /**
     * Busy zones kept after a reload, each with the newly configured zones waiting to take
     * its place once its cycle ends. An empty list means the zone was removed from the config.
     */
    private final Map<ExtractionZone, List<ExtractionZone>> waiting = new LinkedHashMap<>();

    public ExtractionManager(SettingsProvider settingsProvider) {
        settingsProvider.getSettings().getExtractionZones()
                .forEach((world, list) -> zones.put(world, new ArrayList<>(list)));
    }

    /**
     * Swaps in the zones from a reloaded config without interrupting gameplay (owner rule:
     * a reload never resets a zone mid-way). Idle zones are replaced at once. A zone that is
     * counting down, has its portal open or is down keeps running with its current tasks;
     * new zones that overlap it wait until its cycle ends, then take over. A busy zone that
     * was removed from the config finishes its cycle (and puts its gate back) and then goes.
     */
    public void reload(Map<String, List<ExtractionZone>> configured) {
        promoteIdleZones();

        List<ExtractionZone> busy = new ArrayList<>();
        zones.values().forEach(list -> list.stream().filter(ExtractionZone::isBusy).forEach(busy::add));

        Map<String, List<ExtractionZone>> next = new HashMap<>();
        waiting.clear();
        for (ExtractionZone zone : busy) {
            waiting.put(zone, new ArrayList<>());
            next.computeIfAbsent(zone.getWorld(), w -> new ArrayList<>()).add(zone);
        }
        for (List<ExtractionZone> list : configured.values()) {
            for (ExtractionZone zone : list) {
                ExtractionZone blocker = busy.stream().filter(b -> b.overlaps(zone)).findFirst().orElse(null);
                if (blocker != null) {
                    waiting.get(blocker).add(zone);
                } else {
                    next.computeIfAbsent(zone.getWorld(), w -> new ArrayList<>()).add(zone);
                }
            }
        }
        zones = next;
    }

    /** Replaces kept-over zones whose cycle has ended with the zones that were waiting for them. */
    private void promoteIdleZones() {
        if (waiting.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<ExtractionZone, List<ExtractionZone>>> it = waiting.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ExtractionZone, List<ExtractionZone>> entry = it.next();
            ExtractionZone old = entry.getKey();
            if (old.isBusy()) {
                continue;
            }
            List<ExtractionZone> worldZones = zones.get(old.getWorld());
            if (worldZones != null) {
                worldZones.remove(old);
            }
            for (ExtractionZone replacement : entry.getValue()) {
                zones.computeIfAbsent(replacement.getWorld(), w -> new ArrayList<>()).add(replacement);
            }
            it.remove();
        }
    }

    /**
     * Resets every zone: stops its tasks, hides its boss bars and puts any open portal gate
     * and beacon glass back. Call when the plugin stops.
     */
    public void resetAll(TaskService taskService) {
        for (List<ExtractionZone> list : zones.values()) {
            for (ExtractionZone zone : list) {
                zone.reset(taskService);
            }
        }
    }

    public ExtractionZone getZone(Location loc) {
        promoteIdleZones();
        List<ExtractionZone> worldZones = zones.get(loc.getWorld().getName());
        if (worldZones == null) return null;

        for (ExtractionZone zone : worldZones) {
            if (zone.contains(loc)) {
                return zone;
            }
        }
        return null;
    }

    public boolean isInPortal(Location loc) {
        promoteIdleZones();
        List<ExtractionZone> worldZones = zones.get(loc.getWorld().getName());
        if (worldZones == null) return false;
        return worldZones.stream().anyMatch(zone -> zone.inPortal(loc));
    }

    public List<ExtractionZone> getZones(String world) {
        promoteIdleZones();
        return List.copyOf(zones.getOrDefault(world, Collections.emptyList()));
    }

    public ExtractionZone getRandomZone(String worldName) {
        List<ExtractionZone> worldZones = getZones(worldName);
        if (worldZones.isEmpty()) return null;
        return worldZones.get(ThreadLocalRandom.current().nextInt(worldZones.size()));
    }

    public Location getBorderCenter(String worldName, Location fallbackSpawn, ExtractionZone zone) {
        ExtractionZone selectedZone = zone != null ? zone : getRandomZone(worldName);

        if (selectedZone != null) {
            Location center = selectedZone.getCenterLocation();
            if (center != null && center.getWorld() != null) {
                return center;
            }

            Location beacon = selectedZone.getBeaconLoc();
            if (beacon != null && beacon.getWorld() != null) {
                return beacon.clone();
            }
        }

        World world = Bukkit.getWorld(worldName);
        if (fallbackSpawn != null && world != null) {
            return new Location(world, fallbackSpawn.getX(), fallbackSpawn.getY(), fallbackSpawn.getZ());
        }

        return world != null ? world.getSpawnLocation() : fallbackSpawn;
    }

    public double getFinalBorderSize(double fallbackSize, ExtractionZone zone) {
        if (zone == null) {
            return fallbackSize;
        }

        int widthX = zone.getMaxX() - zone.getMinX() + 1;
        int widthZ = zone.getMaxZ() - zone.getMinZ() + 1;
        return Math.max(1.0, Math.max(widthX, widthZ));
    }

    private int[] toIntArray(List<?> list) {
        if (list == null || list.size() < 3) return new int[]{0, 0, 0};
        return list.stream().mapToInt(o -> ((Number) o).intValue()).toArray();
    }

    private List<Double> toDoubleList(List<?> list) {
        if (list == null || list.isEmpty()) return List.of();
        List<Double> result = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Number num) result.add(num.doubleValue());
        }
        return result;
    }
}
