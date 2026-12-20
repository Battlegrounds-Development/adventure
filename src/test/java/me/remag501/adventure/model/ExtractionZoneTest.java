package me.remag501.adventure.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import me.remag501.core.api.task.KeyedTickable;
import me.remag501.core.api.task.TaskService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class ExtractionZoneTest {

    /** Records stopTask calls; nothing else is used by ExtractionZone. */
    private static final class RecordingTasks implements TaskService {
        final List<String> stopped = new ArrayList<>();

        @Override
        public void stopTask(UUID ownerId, String namespace) {
            stopped.add(ownerId + ":" + namespace);
        }

        @Override
        public void subscribe(UUID o, String c, int d, int i, boolean dup, Predicate<Integer> l) {
        }

        @Override
        public void subscribe(UUID o, String c, int d, int i, Predicate<Integer> l) {
        }

        @Override
        public void subscribe(UUID id, int d, int i, Predicate<Integer> l) {
        }

        @Override
        public void subscribe(UUID id, int i, Predicate<Integer> l) {
        }

        @Override
        public void subscribe(UUID id, Predicate<Integer> l) {
        }

        @Override
        public void delay(int delayTicks, Runnable logic) {
        }

        @Override
        public void subscribe(KeyedTickable tickable) {
        }
    }

    private ServerMock server;
    private World world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("sahara");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private ExtractionZone zone() {
        return new ExtractionZone("sahara",
                new int[]{0, 60, 0}, new int[]{10, 70, 10},
                new int[]{0, 60, 0}, new int[]{1, 61, 0},
                List.of(5.0, 59.0, 5.0), null);
    }

    @Test
    void gateIsRestoredToItsOriginalBlocks() {
        world.getBlockAt(0, 60, 0).setType(Material.IRON_BARS);
        world.getBlockAt(1, 61, 0).setType(Material.OAK_FENCE);
        ExtractionZone zone = zone();

        zone.openGate();
        assertEquals(Material.AIR, world.getBlockAt(0, 60, 0).getType());
        assertTrue(zone.isGateOpen());

        zone.openGate(); // a second open must not record AIR as the original
        zone.closeGate();
        assertEquals(Material.IRON_BARS, world.getBlockAt(0, 60, 0).getType());
        assertEquals(Material.OAK_FENCE, world.getBlockAt(1, 61, 0).getType());
        assertFalse(zone.isGateOpen());
    }

    @Test
    void startExtractionCountsEveryPlayerInTheZone() {
        PlayerMock a = server.addPlayer();
        PlayerMock b = server.addPlayer();
        ExtractionZone zone = zone();

        zone.startExtraction(Bukkit.createBossBar("t", BarColor.GREEN, BarStyle.SOLID), List.of(a, b));
        zone.removeExtractingPlayer(a);

        assertTrue(zone.isExtracting());
        assertFalse(zone.isEmpty(), "b is still in the zone");
    }

    @Test
    void resetStopsAllZoneTasksRestoresTheGateAndReEnables() {
        world.getBlockAt(0, 60, 0).setType(Material.IRON_BARS);
        ExtractionZone zone = zone();
        RecordingTasks tasks = new RecordingTasks();
        PlayerMock player = server.addPlayer();

        zone.startExtraction(Bukkit.createBossBar("t", BarColor.GREEN, BarStyle.SOLID), List.of(player));
        zone.openGate();
        zone.setEnabled(false);
        zone.setPortalOpen(true);

        zone.reset(tasks);

        UUID owner = zone.getTaskOwner();
        assertTrue(tasks.stopped.contains(owner + ":" + ExtractionZone.TASK_COUNTDOWN));
        assertTrue(tasks.stopped.contains(owner + ":" + ExtractionZone.TASK_PORTAL));
        assertTrue(tasks.stopped.contains(owner + ":" + ExtractionZone.TASK_DOWN));
        assertEquals(Material.IRON_BARS, world.getBlockAt(0, 60, 0).getType());
        assertEquals(Material.LIME_STAINED_GLASS, world.getBlockAt(5, 60, 5).getType());
        assertFalse(zone.isExtracting());
        assertFalse(zone.isPortalOpen());
        assertTrue(zone.isEnabled());
    }

    @Test
    void eachZoneHasItsOwnTaskOwner() {
        assertNotEquals(zone().getTaskOwner(), zone().getTaskOwner());
    }
}
