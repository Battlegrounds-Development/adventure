package me.remag501.adventure.setting;

import me.remag501.adventure.AdventurePlugin;

public class SettingsProvider {

    private AdventureSettings settings;

    public SettingsProvider(AdventurePlugin plugin) {
        updateConfig(plugin);
    }

    /** Wraps already-parsed settings. Used by tests, which have no plugin instance. */
    public SettingsProvider(AdventureSettings settings) {
        this.settings = settings;
    }

    public void updateConfig(AdventurePlugin plugin) {
        settings = new AdventureSettings(plugin.getConfig());
    }

    public AdventureSettings getSettings() {
        return settings;
    }

}
