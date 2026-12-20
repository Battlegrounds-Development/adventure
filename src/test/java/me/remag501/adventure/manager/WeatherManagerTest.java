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
    void reloadDuringARunningBlizzardKeepsItGoingAndTheNextRunUsesTheNewConfig() {
        // Every minute, 50 seconds long.
        models.add(new WeatherModel("blizzard", "icycavern", 50, 50, 1, 1));
        WeatherManager manager = manager();
        tasks.advance(MINUTE + 20);                       // 1:01, blizzard running
        assertEquals(1, effect.count("start:icycavern"));

        // New config: every 2 minutes, 10 seconds long.
        models.set(0, new WeatherModel("blizzard", "icycavern", 10, 10, 2, 2));
        manager.reload();

        assertEquals(0, effect.count("stop:icycavern"), "reload must not end running weather");
        assertTrue(manager.isRunning("icycavern"));
        tasks.advance(47 * 20);                            // 1:48
        assertEquals(0, effect.count("stop:icycavern"), "the run keeps its rolled 50 s duration");
        assertTrue(effect.count("tick:icycavern") > 40, "the effect keeps ticking after reload");
        tasks.advance(3 * 20);                             // 1:51
        assertEquals(1, effect.count("stop:icycavern"));

        // The timer set before the reload still fires at 2:00, now with the new 10 s duration.
        tasks.advance(10 * 20);                            // 2:01
        assertEquals(2, effect.count("start:icycavern"));
        tasks.advance(10 * 20);                            // 2:11
        assertEquals(2, effect.count("stop:icycavern"), "next run must use the new duration");

        // ...and the new 2-minute frequency: nothing at 3:00, next run at 4:00.
        tasks.advance(108 * 20);                           // 3:59
        assertEquals(2, effect.count("start:icycavern"));
        tasks.advance(2 * 20);                             // 4:01
        assertEquals(3, effect.count("start:icycavern"));
    }

    @Test
    void aModelRemovedOnReloadFinishesItsRunAndIsNotScheduledAgain() {
        models.add(new WeatherModel("blizzard", "icycavern", 30, 30, 1, 1));
        WeatherManager manager = manager();
        tasks.advance(MINUTE + 20);

        models.clear();
        manager.reload();

        assertEquals(0, effect.count("stop:icycavern"), "reload must not cut the run short");
        tasks.advance(30 * 20);
        assertEquals(1, effect.count("stop:icycavern"));
        tasks.advance(10 * MINUTE);
        assertEquals(1, effect.count("start:icycavern"), "a removed model must not start again");
        assertEquals(0, tasks.taskCount());
    }

    @Test
    void aModelAddedOnReloadIsScheduled() {
        models.add(new WeatherModel("blizzard", "icycavern", 30, 30, 1, 1));
        WeatherManager manager = manager();
        tasks.advance(20);

        models.add(new WeatherModel("blizzard", "sahara", 30, 30, 1, 1));
        manager.reload();
        manager.reload(); // a second reload must not add a second chain

        tasks.advance(MINUTE);
        assertEquals(1, effect.count("start:icycavern"));
        assertEquals(1, effect.count("start:sahara"));
    }

    @Test
    void stopAllEndsRunningWeatherAndStopsTheSchedule() {
        models.add(new WeatherModel("blizzard", "icycavern", 30, 30, 1, 1));
        WeatherManager manager = manager();
        tasks.advance(MINUTE + 20);

        manager.stopAll();

        assertEquals(1, effect.count("stop:icycavern"));
        assertEquals(0, tasks.taskCount());
        tasks.advance(10 * MINUTE);
        assertEquals(1, effect.count("start:icycavern"), "no weather may start after disable");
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
