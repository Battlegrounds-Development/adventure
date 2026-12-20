package me.remag501.adventure.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import me.remag501.adventure.listener.ExtractionListener;
import me.remag501.adventure.model.ExtractionZone;
import me.remag501.adventure.setting.AdventureSettings;
import me.remag501.adventure.setting.SettingsProvider;
import me.remag501.core.api.event.EventService;
import me.remag501.core.api.event.SubscriptionBuilder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerMoveEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Drives a real extraction cycle through {@link ExtractionListener} with a manual tick clock,
 * and checks the owner's reload rule: a reload never resets a zone mid-way or leaves a gate
 * as air, and the new config applies from the zone's next cycle.
 */
class ExtractionReloadTest {

    /** Collects subscriptions and calls their handlers directly (the rotation filter is skipped). */
    private static final class FakeEvents implements EventService {
        private final List<SubscriptionBuilder.Spec<?>> specs = new ArrayList<>();

        @Override
        public <T extends Event> SubscriptionBuilder<T> subscribe(Class<T> eventClass) {
            return new SubscriptionBuilder<>(eventClass, specs::add);
        }

        @Override
        public void unregisterListener(UUID ownerId, String namespace) {
        }

        @SuppressWarnings("unchecked")
        <T extends Event> void fire(T event) {
            for (SubscriptionBuilder.Spec<?> spec : specs) {
                if (spec.eventClass().isInstance(event)) {
                    ((SubscriptionBuilder.Spec<T>) spec).handler().accept(event);
                }
            }
        }
    }

    /** A provider whose settings the test can swap, like {@code updateConfig} does on reload. */
    private static final class SwappableSettings extends SettingsProvider {
        private AdventureSettings current;

        SwappableSettings(AdventureSettings settings) {
            super(settings);
            current = settings;
        }

        @Override
        public AdventureSettings getSettings() {
            return current;
        }
    }

    // Countdown 5 s, portal 5 s, down 7 s; tasks run every 20 ticks, first run after 20.
    private static final int COUNTDOWN_DONE = 6 * 20 + 5;
    private static final int PORTAL_DONE = 6 * 20;
    private static final int DOWN_DONE = 8 * 20;

    private ServerMock server;
    private World world;
    private FakeTaskService tasks;
    private FakeEvents events;
    private SwappableSettings provider;
    private ExtractionManager manager;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("sahara");
        tasks = new FakeTaskService();
        events = new FakeEvents();
        provider = new SwappableSettings(settings(5, List.of(zoneConfig())));
        manager = new ExtractionManager(provider);
        new ExtractionListener(events, tasks, manager, null, provider);

        for (Location gate : gateBlocks()) {
            gate.getBlock().setType(Material.IRON_BARS);
        }
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static Map<String, Object> zoneConfig() {
        return Map.of(
                "min", List.of(0, 60, 0), "max", List.of(10, 70, 10),
                "portal_min", List.of(0, 60, 0), "portal_max", List.of(1, 61, 0));
    }

    private static AdventureSettings settings(int portalSeconds, List<Map<String, Object>> saharaZones) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(ExtractionReloadTest.class.getResourceAsStream("/config.yml")),
                StandardCharsets.UTF_8));
        config.set("extraction.duration", 5);
        config.set("extraction.portal-open-seconds", portalSeconds);
        config.set("extraction.down-seconds", 7);
        config.set("extraction.alert-seconds", -1); // particles/sounds aren't what's under test
        config.set("extraction.zones", null);
        config.set("extraction.zones.sahara", saharaZones);
        return new AdventureSettings(config);
    }

    private List<Location> gateBlocks() {
        return List.of(new Location(world, 0, 60, 0), new Location(world, 1, 60, 0),
                new Location(world, 0, 61, 0), new Location(world, 1, 61, 0));
    }

    private boolean gateClosed() {
        return gateBlocks().stream().allMatch(l -> l.getBlock().getType() == Material.IRON_BARS);
    }

    private boolean gateOpen() {
        return gateBlocks().stream().allMatch(l -> l.getBlock().getType() == Material.AIR);
    }

    private Location inZone() {
        return new Location(world, 5, 65, 5);
    }

    /** Walks the player into the zone (or one block within it), which starts an extraction. */
    private void walkInto(Location from) {
        Location to = inZone();
        player.teleport(to);
        events.fire(new PlayerMoveEvent(player, from, to));
    }

    private void reload(int portalSeconds, List<Map<String, Object>> saharaZones) {
        AdventureSettings next = settings(portalSeconds, saharaZones);
        provider.current = next;
        manager.reload(next.getExtractionZones());
    }

    @Test
    void reloadDuringThePortalPhaseKeepsTheZoneOpenAndClosesItProperlyAfterwards() {
        walkInto(new Location(world, 20, 65, 20));
        tasks.advance(COUNTDOWN_DONE);
        ExtractionZone zone = manager.getZone(inZone());
        assertTrue(zone.isPortalOpen());
        assertTrue(gateOpen());

        reload(3, List.of(zoneConfig())); // same zone, shorter portal

        assertSame(zone, manager.getZone(inZone()), "the running zone must stay in place");
        assertTrue(zone.isPortalOpen(), "reload must not close the portal early");
        assertTrue(gateOpen());

        tasks.advance(PORTAL_DONE);
        assertTrue(gateClosed(), "the gate must be put back when the portal phase ends");
        assertTrue(zone.isDown());
        assertSame(zone, manager.getZone(inZone()), "still the old zone during its down phase");

        tasks.advance(DOWN_DONE);
        ExtractionZone replacement = manager.getZone(inZone());
        assertNotSame(zone, replacement, "the reloaded zone takes over after the cycle");
        assertTrue(replacement.isEnabled());
        assertTrue(gateClosed());

        // The next cycle runs on the new zone with the new 3 s portal, and closes cleanly.
        walkInto(new Location(world, 6, 65, 6));
        tasks.advance(COUNTDOWN_DONE);
        assertTrue(replacement.isPortalOpen());
        assertTrue(gateOpen());
        tasks.advance(4 * 20 + 5);
        assertFalse(replacement.isPortalOpen(), "new portal duration applies from the next cycle");
        assertTrue(gateClosed());
    }

    @Test
    void aZoneRemovedOnReloadFinishesItsCycleAndThenGoes() {
        walkInto(new Location(world, 20, 65, 20));
        tasks.advance(COUNTDOWN_DONE);
        ExtractionZone zone = manager.getZone(inZone());
        assertTrue(zone.isPortalOpen());

        reload(5, List.of());

        assertSame(zone, manager.getZone(inZone()));
        tasks.advance(PORTAL_DONE + DOWN_DONE);
        assertTrue(gateClosed());
        assertNull(manager.getZone(inZone()), "the removed zone is gone once its cycle ended");
        assertEquals(0, tasks.taskCount());
    }

    @Test
    void reloadDuringTheCountdownLetsItComplete() {
        walkInto(new Location(world, 20, 65, 20));
        tasks.advance(2 * 20 + 5);
        ExtractionZone zone = manager.getZone(inZone());
        assertTrue(zone.isExtracting());

        reload(5, List.of(zoneConfig()));

        assertTrue(zone.isExtracting(), "reload must not cancel the countdown");
        tasks.advance(COUNTDOWN_DONE);
        assertTrue(zone.isPortalOpen());
    }

    @Test
    void disableDuringThePortalPhaseRestoresTheGate() {
        walkInto(new Location(world, 20, 65, 20));
        tasks.advance(COUNTDOWN_DONE);
        assertTrue(gateOpen());

        manager.resetAll(tasks);

        assertTrue(gateClosed(), "a server stop must not leave the gate as air");
        assertEquals(0, tasks.taskCount(), "no zone task may survive disable");
        assertTrue(manager.getZone(inZone()).isEnabled());
    }
}
