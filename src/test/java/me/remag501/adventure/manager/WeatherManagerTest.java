package me.remag501.adventure.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.remag501.adventure.model.WeatherModel;
import me.remag501.adventure.weather.WeatherEffect;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class WeatherManagerTest {

    private static final int MINUTE = 60 * 20;

    /** Records start/tick/stop calls. */
    private static final class RecordingEffect implements WeatherEffect {
        final List<String> calls = new ArrayList<>();

        @Override
        public void start(World world) {
            calls.add("start:" + world.getName());
        }

        @Override
        public void tick(World world) {
            calls.add("tick:" + world.getName());
        }

        @Override
        public void stop(World world) {
            calls.add("stop:" + world.getName());
        }

        long count(String prefix) {
            return calls.stream().filter(c -> c.startsWith(prefix)).count();
        }
    }

    private FakeTaskService tasks;
    private RecordingEffect effect;
    private List<WeatherModel> models;

    @BeforeEach
    void setUp() {
        MockBukkit.mock().addSimpleWorld("icycavern");
        MockBukkit.getMock().addSimpleWorld("sahara");
        tasks = new FakeTaskService();
        effect = new RecordingEffect();
        models = new ArrayList<>();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private WeatherManager manager() {
        return new WeatherManager(tasks, () -> models, Map.of("blizzard", effect));
    }

    @Test
    void stopsTheEffectWhenTheDurationEnds() {
        // 1 minute until start, then 10 seconds of weather.
        models.add(new WeatherModel("blizzard", "icycavern", 10, 10, 1, 1));
        manager();

        tasks.advance(MINUTE);
        assertEquals(1, effect.count("start:icycavern"));

        tasks.advance(10 * 20);
        assertEquals(1, effect.count("stop:icycavern"), "stop() was never called, so the storm never cleared");
        assertEquals(0, tasks.taskCount(), "tick task must be gone after the weather ends");
    }

    @Test
    void twoModelsOfTheSameTypeDoNotReplaceEachOthersTickTask() {
        models.add(new WeatherModel("blizzard", "icycavern", 30, 30, 1, 1));
        models.add(new WeatherModel("blizzard", "sahara", 30, 30, 1, 1));
        manager();

        tasks.advance(MINUTE + 20);
        assertTrue(effect.count("tick:icycavern") > 0);
        assertTrue(effect.count("tick:sahara") > 0);
        assertEquals(2, tasks.taskCount());
    }

    @Test
    void reloadStopsRunningWeatherAndSchedulesTheNewConfig() {
        models.add(new WeatherModel("blizzard", "icycavern", 30, 30, 1, 1));
        WeatherManager manager = manager();
        tasks.advance(MINUTE + 20);
        assertEquals(1, effect.count("start:icycavern"));

        models.clear();
        models.add(new WeatherModel("blizzard", "sahara", 30, 30, 1, 1));
        manager.reload();

        assertEquals(1, effect.count("stop:icycavern"));
        tasks.advance(5 * MINUTE);
        assertEquals(1, effect.count("start:icycavern"), "old config must not keep firing after reload");
        assertTrue(effect.count("start:sahara") >= 1, "new config must be scheduled after reload");
    }

    @Test
    void anOverlappingRunIsNotCutShortByThePreviousRunsTimer() {
        // Starts every minute, lasts 90 seconds: the second run starts before the first ends.
        models.add(new WeatherModel("blizzard", "icycavern", 90, 90, 1, 1));
        manager();

        tasks.advance(MINUTE);        // run 1 starts
        tasks.advance(MINUTE);        // run 2 starts at 2:00
        tasks.advance(30 * 20 + 1);   // run 1's timer fires at 2:30
        assertFalse(effect.calls.contains("stop:icycavern"), "run 1's timer stopped run 2");
    }
}
