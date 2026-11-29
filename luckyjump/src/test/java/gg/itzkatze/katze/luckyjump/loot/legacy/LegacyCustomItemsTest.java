package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LegacyCustomItemsTest {
    @TempDir Path data;

    @Test
    void choosesArmorFromTheDeclaredVanillaMaterial() throws IOException {
        Path pack = data.resolve(LegacyPackSource.DIRECTORY);
        Path additions = Files.createDirectories(pack.resolve("config/item_additions"));
        Files.writeString(pack.resolve("drops.txt"), "ID=lootplusplus:eta_chestplate\n");
        Files.writeString(additions.resolve("chestplates.txt"), "eta_chestplate_____Eta Chestplate_____diamond_____lootplusplus:eta_layer_1\n"
                + "rusty_chestplate_____Rusty Chestplate_____minecraft:iron_ingot_____lootplusplus:rusty_layer_1\n"
                + "shade_chestplate_____Shade Chestplate_____lootplusplus:shade_material_____lootplusplus:shade_layer_1\n");
        Files.writeString(additions.resolve("materials.txt"),
                "lootplusplus:shade_material_____-100_____400_____200000_____150.0_____800.0_____3000_____5000_____50-80-70-40\n");
        var source = LegacyPackSource.read(data, "");
        var items = LegacyCustomItems.read(source, new LegacyBlockResourcePacks.Models(Set.of(), Set.of("shade_chestplate")));
        assertEquals(Material.DIAMOND_CHESTPLATE, items.get("lootplusplus:eta_chestplate").material());
        assertEquals(Material.IRON_CHESTPLATE, items.get("lootplusplus:rusty_chestplate").material());
        var shade = items.get("lootplusplus:shade_chestplate");
        assertEquals(Material.DIAMOND_CHESTPLATE, shade.material());
        assertEquals(3000, shade.armor().profile().enchantability());
        assertEquals(5000, shade.armor().profile().durabilityFactor());
        assertArrayEquals(new int[]{50, 80, 70, 40}, shade.armor().profile().defense());
        assertEquals("legacy/shade_chestplate", shade.armor().model().getKey());
        assertNull(shade.model());
        assertNull(LegacyCustomItems.read(source, Set.of()).get(shade.id()).armor().model());
    }

    @Test
    void importsDeclaredItemAndBlockTypesAndRepairsTheBlueOrbNamespace() throws IOException {
        Path pack = data.resolve(LegacyPackSource.DIRECTORY);
        Path additions = Files.createDirectories(pack.resolve("config/item_additions"));
        Files.createDirectories(pack.resolve("config/block_additions"));
        Files.writeString(pack.resolve("drops.txt"), "ID=loorplusplus:blue_orb,amount=#rand(5-10)\nID=lootplusplus:sky_scroll,NBTTag=(display=(Name=\"Sky Scroll\"))luck=0\n");
        Files.writeString(additions.resolve("generic_items.txt"), "blue_orb_____Blue Orb_____true\n");
        Files.writeString(additions.resolve("thrown.txt"), "sky_scroll_____Sky Scroll_____true\nsand_ball_____Sand Ball_____true\nsink_ball_____Sink Ball_____true\n");
        Files.writeString(pack.resolve("config/block_additions/generic.txt"), "gift_____Gift_____rock_____false_____false_____1.0_____5.0_____pickaxe\n");
        var parsed = LegacyCustomItems.read(LegacyPackSource.read(data, ""), Set.of("blue_orb"));
        var orb = parsed.get("loorplusplus:blue_orb");
        assertEquals("Blue Orb", orb.name());
        assertEquals(Material.AMETHYST_SHARD, orb.material());
        assertEquals("legacy/blue_orb", orb.model().getKey());
        assertEquals(Material.SNOWBALL, parsed.get("lootplusplus:sky_scroll").material());
        assertEquals(Material.SANDSTONE, parsed.get("lootplusplus:gift").material());
        assertEquals("lootplusplus:sky_scroll", parsed.get("lootplusplus:sky_scrool").id());
        assertNull(parsed.get("lootplusplus:sank_ball"));
        var loaded = OverpoweredLuckyDrops.load(data, "", material -> true, material -> true);
        assertEquals(2, loaded.drops().entries().size());
        Files.writeString(additions.resolve("generic_items.txt"), "blue_orb_____Blue Stone_____true\n");
        var updated = OverpoweredLuckyDrops.load(data, "", material -> true, material -> true);
        assertNotEquals(loaded.fingerprint(), updated.fingerprint());
        assertEquals(loaded.previousFingerprint(), updated.previousFingerprint());
    }
}
