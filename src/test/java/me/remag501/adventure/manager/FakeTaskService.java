package me.remag501.adventure.manager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import me.remag501.core.api.task.KeyedTickable;
import me.remag501.core.api.task.TaskService;

/** In-memory TaskService with a manual tick clock, mirroring core's keyed-task semantics. */
final class FakeTaskService implements TaskService {

    private record Delayed(long dueTick, Runnable logic) {
    }

    private record Repeating(int interval, Predicate<Integer> logic, long startTick) {
    }

    private final Map<String, Repeating> tasks = new LinkedHashMap<>();
    private final List<Delayed> delayed = new ArrayList<>();
    private long tick;

    @Override
    public void subscribe(UUID ownerId, String category, int delay, int interval, boolean allowDuplicates, Predicate<Integer> logic) {
        String key = ownerId + ":" + category + (allowDuplicates ? "-" + UUID.randomUUID() : "");
        tasks.put(key, new Repeating(Math.max(1, interval), logic, tick + delay));
    }

    @Override
    public void subscribe(UUID ownerId, String category, int delay, int interval, Predicate<Integer> logic) {
        subscribe(ownerId, category, delay, interval, false, logic);
    }

    @Override
    public void subscribe(UUID id, int delay, int interval, Predicate<Integer> logic) {
        subscribe(id, "general", delay, interval, logic);
    }

    @Override
    public void subscribe(UUID id, int interval, Predicate<Integer> logic) {
        subscribe(id, 0, interval, logic);
    }

    @Override
    public void subscribe(UUID id, Predicate<Integer> logic) {
        subscribe(id, "general", 0, 1, logic);
    }

    @Override
    public void delay(int delayTicks, Runnable logic) {
        delayed.add(new Delayed(tick + delayTicks, logic));
    }

    @Override
    public void stopTask(UUID ownerId, String namespace) {
        String prefix = ownerId + ":" + namespace;
        tasks.keySet().removeIf(key -> key.startsWith(prefix));
    }

    @Override
    public void subscribe(KeyedTickable tickable) {
        subscribe(tickable.getOwnerId(), tickable.getTaskType(), 0, 1, true, ticks -> tickable.tick());
    }

    boolean hasTask(UUID ownerId, String category) {
        return tasks.containsKey(ownerId + ":" + category);
    }

    int taskCount() {
        return tasks.size();
    }

    /** Advances the clock one tick at a time, running due delayed tasks and repeating tasks. */
    void advance(long ticks) {
        for (long i = 0; i < ticks; i++) {
            tick++;
            List<Delayed> due = new ArrayList<>();
            for (Iterator<Delayed> it = delayed.iterator(); it.hasNext(); ) {
                Delayed d = it.next();
                if (d.dueTick() <= tick) {
                    due.add(d);
                    it.remove();
                }
            }
            due.forEach(d -> d.logic().run());

            for (Map.Entry<String, Repeating> entry : List.copyOf(tasks.entrySet())) {
                Repeating task = entry.getValue();
                long elapsed = tick - task.startTick();
                if (elapsed >= 0 && elapsed % task.interval() == 0 && tasks.get(entry.getKey()) == task) {
                    if (task.logic().test((int) elapsed)) {
                        tasks.remove(entry.getKey());
                    }
                }
            }
        }
    }
}
