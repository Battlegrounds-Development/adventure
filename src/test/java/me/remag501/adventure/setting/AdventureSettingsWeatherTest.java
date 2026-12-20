package me.remag501.adventure.setting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import me.remag501.adventure.model.WeatherModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class AdventureSettingsWeatherTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock(); // parseWeather logs through Bukkit
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static Map<String, Object> entry() {
        Map<String, Object> map = new HashMap<>();
        map.put("type", "blizzard");
        map.put("world", "icycavern");
        map.put("min_duration", 20);
        map.put("max_duration", 50);
        map.put("min_frequency", 1);
        map.put("max_frequency", 3);
        return map;
    }

    @Test
    void parsesAValidEntry() {
        WeatherModel model = AdventureSettings.parseWeather(entry());
        assertNotNull(model);
        assertEquals("blizzard", model.getType());
        assertEquals("icycavern", model.getWorld());
    }

    @Test
    void acceptsDecimalNumbers() {
        Map<String, Object> map = entry();
        map.put("max_duration", 50.0);
        assertNotNull(AdventureSettings.parseWeather(map));
    }

    @Test
    void skipsAnEntryWithAMissingKey() {
        Map<String, Object> map = entry();
        map.remove("max_frequency");
        assertNull(AdventureSettings.parseWeather(map));
    }

    @Test
    void clampsZeroFrequencyToOneMinute() {
        Map<String, Object> map = entry();
        map.put("min_frequency", 0);
        map.put("max_frequency", 0);
        assertEquals(1, AdventureSettings.parseWeather(map).randomFrequencyMinutes());
    }
}
