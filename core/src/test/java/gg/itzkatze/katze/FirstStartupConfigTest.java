package gg.itzkatze.katze;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FirstStartupConfigTest {
    @TempDir Path directory;

    @Test
    void marksFirstStartupCompleteWithoutDiscardingPackSettingsAddedOnDisk() throws Exception {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, """
                first-startup: true
                luckyjump:
                  resource-pack:
                    overpowered:
                      - file: 'LuckyBlockShade.zip'
                        url: 'https://example.com/shade.zip'
                """);

        KatzeGames.completeFirstStartupConfig(file.toFile());
        var saved = new YamlConfiguration();
        saved.load(file.toFile());
        assertFalse(saved.getBoolean("first-startup"));
        assertEquals(Map.of("file", "LuckyBlockShade.zip", "url", "https://example.com/shade.zip"),
                saved.getMapList("luckyjump.resource-pack.overpowered").getFirst());

        String contents = Files.readString(file) + "\n# keep this edit\n";
        Files.writeString(file, contents);
        KatzeGames.completeFirstStartupConfig(file.toFile());
        assertEquals(contents, Files.readString(file));
    }
}
