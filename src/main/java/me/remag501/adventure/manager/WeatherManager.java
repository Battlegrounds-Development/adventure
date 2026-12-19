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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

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

    /** Bumped on reload so schedule chains started for the old config stop re-arming. */
    private int generation;
    private long nextRunId;

    public WeatherManager(TaskService taskService, SettingsProvider settingsProvider) {
        this(taskService, () -> settingsProvider.getSettings().getWeatherModels(), DEFAULT_REGISTRY);
    }

    WeatherManager(TaskService taskService, Supplier<List<WeatherModel>> modelSource, Map<String, WeatherEffect> registry) {
        this.taskService = taskService;
        this.modelSource = modelSource;
        this.registry = registry;
        startScheduling();
    }

    /**
     * Ends any running weather and schedules the models from the current config.
     * Before, reload swapped the list but the old schedule chains kept firing forever
     * and new or changed models were never scheduled.
     */
    public void reload() {
        generation++;
        stopAll();
        startScheduling();
    }

    /** Ends every running weather effect (clears the storm and tells players). */
    public void stopAll() {
        for (UUID owner : List.copyOf(active.keySet())) {
            finish(owner, active.get(owner).runId());
        }
    }

    private void startScheduling() {
        List<WeatherModel> models = modelSource.get();
        for (int i = 0; i < models.size(); i++) {
            scheduleNext(models.get(i), taskOwner(models.get(i), i), generation);
        }
    }

    private void scheduleNext(WeatherModel model, UUID owner, int scheduledGeneration) {
        int delayTicks = model.randomFrequencyMinutes() * 60 * 20; // Won't wait for previous weather to finish up

        taskService.delay(delayTicks, () -> {
            if (scheduledGeneration != generation) {
                return; // Config was reloaded; this chain belongs to the old config.
            }
            startWeather(model, owner);
            scheduleNext(model, owner, scheduledGeneration); // chain forever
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

    /** A distinct task owner per configured model, so two models never share a tick task. */
    private static UUID taskOwner(WeatherModel model, int index) {
        String key = "adventure-weather:" + index + ":" + model.getType() + ":" + model.getWorld();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private record ActiveWeather(WeatherEffect effect, String worldName, long runId) {
    }
}
