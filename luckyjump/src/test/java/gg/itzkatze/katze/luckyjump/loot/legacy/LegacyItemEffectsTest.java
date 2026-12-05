package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    @Test
    void importsParameterizedKillAndSummonProjectileActions() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY).resolve("config/item_additions"));
        Files.writeString(data.resolve(LegacyPackSource.DIRECTORY).resolve("drops.txt"), "ID=apple\n");
        Files.writeString(folder.resolve("thrown.txt"), """
                mars_gaz_____Mars Gaz_____true_____0.0_____1.0_____0.05_____0.0_____1.0_____c-1-kill @e[r=1]
                galaxy.dynamite_____dynamite_____false_____0.0_____1.0_____0.05_____0.0_____1.0_____c-1-summon PrimedTnt
                galaxy.galaxy_gaz_____galaxy gaz_____true_____0.0_____1.0_____0.05_____0.0_____1.0_____c-1-kill @e[r=10]%%%%%c-1-summon Silverfish
                """);
        var definitions = LegacyItemEffects.read(LegacyPackSource.read(data, ""));
        assertEquals(List.of(), definitions.diagnostics());

        var gas = definitions.projectiles().get("lootplusplus:mars_gaz").getFirst();
        assertEquals(LegacyItemEffects.Kind.DEATH, gas.kind());
        assertEquals(1, gas.power());
        assertEquals(10, definitions.projectiles().get("lootplusplus:galaxy.galaxy_gaz").getFirst().power());

        var dynamite = definitions.projectiles().get("lootplusplus:galaxy.dynamite").getFirst();
        assertEquals(LegacyItemEffects.Kind.SUMMON, dynamite.kind());
        assertNotNull(EntityType.valueOf(dynamite.entity()));
        assertEquals(List.of(EntityType.SILVERFISH.name()), definitions.projectiles().get("lootplusplus:galaxy.galaxy_gaz").stream()
                .filter(impact -> impact.kind() == LegacyItemEffects.Kind.SUMMON)
                .map(LegacyItemEffects.Impact::entity).toList());
    }

    @Test
    void importsPlainHeldAndRightClickEffectTables() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY).resolve("config/item_effects"));
        Files.writeString(data.resolve(LegacyPackSource.DIRECTORY).resolve("drops.txt"), "ID=apple\n");
        Files.writeString(folder.resolve("held.txt"), """
                lootplusplus:ultimate_plural_sword_____-1_____{}_____5_____10_____1_____1.0_____none
                lootplusplus:ultimate_plural_sword_____-1_____{}_____1_____8_____1_____1.0_____none
                """);
        Files.writeString(folder.resolve("right_click.txt"), """
                lootplusplus:ultimate_plural_sword_____-1_____{}_____22_____10_____1_____1.0_____none
                """);
        var definitions = LegacyItemEffects.read(LegacyPackSource.read(data, ""));
        assertTrue(definitions.diagnostics().isEmpty());
        assertEquals(2, definitions.pulses().get("lootplusplus:ultimate_plural_sword").size());
        assertEquals(1, definitions.taps().get("lootplusplus:ultimate_plural_sword").size());
    }
}
