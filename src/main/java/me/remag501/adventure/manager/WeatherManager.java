package me.remag501.adventure.manager;

import me.remag501.adventure.model.WeatherModel;
import me.remag501.adventure.setting.SettingsProvider;
import me.remag501.adventure.weather.BlizzardWeather;
import me.remag501.adventure.weather.WeatherEffect;
import me.remag501.core.api.task.TaskService;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs the configured weather models. Each model has a schedule chain: wait a random
 * frequency, start the weather for a random duration, repeat.
 *
 * <p>Reload rule (owner decision): a reload never ends running weather or resets a waiting
 * schedule. Each chain looks its model up in the current config every time it fires, so the
 * next run uses the new settings. A model removed from the config finishes its current run
 * and then stops; a new model gets its own chain.
 */
public class WeatherManager {

    // Stores a map of all weather types to classes
    private static final Map<String, WeatherEffect> DEFAULT_REGISTRY = Map.of(
            "blizzard", new BlizzardWeather()
    );

    private static final String TICK_TASK = "weather_tick";

    private final TaskService taskService;
    private final Supplier<List<WeatherModel>> modelSource;
    private final Map<String, WeatherEffect> registry;

    /** Weather currently running, keyed by its task owner. */
    private final Map<UUID, ActiveWeather> active = new HashMap<>();

    /** Models (by task owner) that have a schedule chain waiting to fire. */
    private final Set<UUID> scheduled = new HashSet<>();

    /** Set on plugin disable so pending chains don't start weather after the plugin stopped. */
    private boolean stopped;
    private long nextRunId;

    public WeatherManager(TaskService taskService, SettingsProvider settingsProvider) {
        this(taskService, () -> settingsProvider.getSettings().getWeatherModels(), DEFAULT_REGISTRY);
    }

    WeatherManager(TaskService taskService, Supplier<List<WeatherModel>> modelSource, Map<String, WeatherEffect> registry) {
        this.taskService = taskService;
        this.modelSource = modelSource;
        this.registry = registry;
        scheduleNewModels();
    }

    /**
     * Applies a reloaded config without interrupting anything: running weather keeps going
     * until its rolled duration ends, and waiting chains keep their timers but read the new
     * config when they fire. Only models that have no chain yet are scheduled here.
     */
    public void reload() {
        if (stopped) {
            return;
        }
        scheduleNewModels();
    }

    /**
     * Ends every running weather effect (clears the storm and tells players) and stops all
     * schedule chains. Call from the plugin's {@code onDisable}.
     */
    public void stopAll() {
        stopped = true;
        scheduled.clear();
        for (UUID owner : List.copyOf(active.keySet())) {
            finish(owner, active.get(owner).runId());
        }
    }

    private void scheduleNewModels() {
        for (Map.Entry<UUID, WeatherModel> entry : currentModels().entrySet()) {
            if (scheduled.add(entry.getKey())) {
                scheduleNext(entry.getKey(), entry.getValue());
            }
        }
    }

    private void scheduleNext(UUID owner, WeatherModel model) {
        int delayTicks = model.randomFrequencyMinutes() * 60 * 20; // Won't wait for previous weather to finish up

        taskService.delay(delayTicks, () -> {
            if (stopped) {
                return;
            }
            // Use the model as configured now, so a reload applies from the next run.
            WeatherModel current = currentModels().get(owner);
            if (current == null) {
                scheduled.remove(owner); // removed from the config: this chain ends here
                return;
            }
            startWeather(current, owner);
            scheduleNext(owner, current); // chain forever
        });
    }

    private void startWeather(WeatherModel model, UUID owner) {
        World world = Bukkit.getWorld(model.getWorld());
        if (world == null) return;

        WeatherEffect effect = registry.get(model.getType().toLowerCase());
        if (effect == null) return;

        int durationTicks = model.randomDurationSeconds() * 20;
        long runId = ++nextRunId;

        effect.start(world);
        active.put(owner, new ActiveWeather(effect, world.getName(), runId));
        Bukkit.getLogger().info("[Adventure] Starting weather " + model.getType() + " for " + (durationTicks / 20) + " seconds in world " + world.getName() + ".");

        // Replaces the tick task of a previous run of this model, if it is still going.
        taskService.subscribe(owner, TICK_TASK, 0, 20, false, (ticks) -> {
            effect.tick(world);
            return false;
        });

        taskService.delay(durationTicks, () -> finish(owner, runId));
    }

    /**
     * Stops the tick task and calls {@link WeatherEffect#stop(World)}. Ignored if a newer run
     * of the same model has started since, so an old timer can't cut the new run short.
     */
    private void finish(UUID owner, long runId) {
        ActiveWeather weather = active.get(owner);
        if (weather == null || weather.runId() != runId) {
            return;
        }
        active.remove(owner);
        taskService.stopTask(owner, TICK_TASK);

        World world = Bukkit.getWorld(weather.worldName());
        if (world != null) {
            weather.effect().stop(world);
        }
    }

    /**
     * The configured models keyed by task owner. The owner comes from type, world and the
     * model's position among entries with the same type and world, so reordering unrelated
     * entries in the config doesn't change it and a reload finds the same chain again.
     */
    private Map<UUID, WeatherModel> currentModels() {
        Map<UUID, WeatherModel> byOwner = new LinkedHashMap<>();
        Map<String, Integer> seen = new HashMap<>();
        for (WeatherModel model : modelSource.get()) {
            String base = model.getType().toLowerCase() + ":" + model.getWorld();
            int occurrence = seen.merge(base, 1, Integer::sum);
            String key = "adventure-weather:" + base + ":" + occurrence;
            byOwner.put(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)), model);
        }
        return byOwner;
    }

    /** True while weather is running in this world. Visible for tests. */
    boolean isRunning(String worldName) {
        return active.values().stream().anyMatch(w -> w.worldName().equals(worldName));
    }

    private record ActiveWeather(WeatherEffect effect, String worldName, long runId) {
    }
}
