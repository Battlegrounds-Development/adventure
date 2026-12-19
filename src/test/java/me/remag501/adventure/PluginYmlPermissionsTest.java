package me.remag501.adventure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Checks that every permission the code checks with a string literal is declared in plugin.yml.
 */
class PluginYmlPermissionsTest {

    private static final Path PLUGIN_YML = Path.of("src/main/resources/plugin.yml");
    private static final Path SOURCES = Path.of("src/main/java");
    private static final Pattern HAS_PERMISSION = Pattern.compile("hasPermission\\(\\s*\"([^\"]+)\"\\s*\\)");

    private static YamlConfiguration pluginYml() {
        YamlConfiguration yml = new YamlConfiguration();
        // Permission names contain dots, so don't use '.' as the path separator.
        yml.options().pathSeparator('/');
        try {
            yml.load(PLUGIN_YML.toFile());
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("cannot read " + PLUGIN_YML, e);
        }
        return yml;
    }

    private static Set<String> declaredPermissions() {
        ConfigurationSection permissions = pluginYml().getConfigurationSection("permissions");
        return permissions == null ? Set.of() : permissions.getKeys(false);
    }

    private static Set<String> permissionsCheckedInCode() throws IOException {
        Set<String> found = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                Matcher matcher = HAS_PERMISSION.matcher(Files.readString(file));
                while (matcher.find()) {
                    found.add(matcher.group(1));
                }
            }
        }
        return found;
    }

    @Test
    void everyPermissionCheckedInCodeIsDeclared() throws IOException {
        Set<String> used = permissionsCheckedInCode();
        assertFalse(used.isEmpty(), "expected at least one hasPermission(\"...\") call in " + SOURCES);
        Set<String> declared = declaredPermissions();
        for (String permission : used) {
            assertTrue(declared.contains(permission),
                    "permission '" + permission + "' is checked in code but not declared in plugin.yml");
        }
    }

    @Test
    void everyCommandPermissionIsDeclared() {
        ConfigurationSection commands = pluginYml().getConfigurationSection("commands");
        if (commands == null) {
            return;
        }
        Set<String> declared = declaredPermissions();
        for (String command : commands.getKeys(false)) {
            String permission = commands.getString(command + "/permission");
            if (permission != null) {
                assertTrue(declared.contains(permission),
                        "command '" + command + "' uses permission '" + permission + "' that is not declared");
            }
        }
    }
}
