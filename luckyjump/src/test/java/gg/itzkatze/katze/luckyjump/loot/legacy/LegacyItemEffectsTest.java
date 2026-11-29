package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyItemEffectsTest {
    @TempDir Path data;

    @Test
    void importsVanillaAndSupportedPotionCoreEffectsAndReportsUnknownOnes() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY).resolve("config/item_effects"));
        Files.writeString(data.resolve(LegacyPackSource.DIRECTORY).resolve("drops.txt"), "ID=apple\n");
        Path inventory = folder.resolve("in_inventory.txt");
        Files.writeString(inventory, """
                loorplusplus:blue_orb_____-1_____{}_____1_____2_____0_____1.0_____none
                lootplusplus:rainbow_orb_____-1_____{}_____potioncore:flight_____10_____5_____5.0_____none
                lootplusplus:unknown_orb_____-1_____{}_____potioncore:unknown_____10_____1_____1.0_____none
                """);
        var definitions = LegacyItemEffects.read(LegacyPackSource.read(data, ""));
        var owned = definitions.inventory();
        assertEquals("minecraft:speed", owned.get("lootplusplus:blue_orb").getFirst().id());
        assertEquals("potioncore:flight", owned.get("lootplusplus:rainbow_orb").getFirst().id());
        assertEquals(1d, owned.get("lootplusplus:rainbow_orb").getFirst().chance());
        assertEquals(List.of("Unsupported legacy item effect potioncore:unknown"), definitions.diagnostics());

        Files.writeString(inventory, "");
        var changed = LegacyItemEffects.read(LegacyPackSource.read(data, ""));
        assertNotEquals(definitions.fingerprint(), changed.fingerprint());
        assertTrue(changed.inventory().isEmpty());
    }

    @Test
    void onlyAcceptsRecognizedProjectileActions() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY).resolve("config/item_additions"));
        Files.writeString(data.resolve(LegacyPackSource.DIRECTORY).resolve("drops.txt"), "ID=apple\n");
        Files.writeString(folder.resolve("thrown.txt"), """
                lightning_____Lightning_____true_____1.0_____2_____0_____0.0_____1.0_____c-1-summon LightningBolt%%%%%c-1-summon LightningBolt
                kick_____Kick_____true_____1.0_____2_____0_____0.0_____1.0_____c-1-kick @p[r=5]
                """);
        var definitions = LegacyItemEffects.read(LegacyPackSource.read(data, ""));
        assertEquals(1, definitions.projectiles().get("lootplusplus:lightning").size());
        assertEquals(List.of("Unsupported legacy projectile action for lootplusplus:kick"), definitions.diagnostics());
    }
}
