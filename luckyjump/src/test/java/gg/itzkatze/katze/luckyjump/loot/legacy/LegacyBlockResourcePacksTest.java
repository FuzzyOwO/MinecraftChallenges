package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyBlockResourcePacksTest {
    @TempDir Path data;

    @Test
    void followsReferencedSpritesAndResolvesHistoricalItemAliases() throws IOException {
        var folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        writeZip(folder.resolve("Legacy.zip"), Map.ofEntries(
                Map.entry("drops.txt", text("ID=lootplusplus:example.stein_block\n")),
                Map.entry("config/block_additions/generic.txt", text("example.stone_block_____Stone Block_____iron\n")),
                Map.entry("config/item_additions/multitools.txt", text("example.dagger_____Dagger_____sword\n")),
                Map.entry("config/item_additions/leggings.txt", text("example.paladium_leggings_____Paladium Leggings_____diamond_____lootplusplus:shared_layer_2\n")),
                Map.entry("assets/lootplusplus/models/item/example.dagger.json", text("""
                        {"textures":{"layer0":"lootplusplus:items/sprite_dagger"}}
                        """)),
                Map.entry("assets/lootplusplus/models/item/example.paladium_leggings.json", text("""
                        {"textures":{"layer0":"lootplusplus:items/PaladiumLeggings"}}
                        """)),
                Map.entry("assets/lootplusplus/textures/items/sprite_dagger.png", png()),
                Map.entry("assets/lootplusplus/textures/items/PaladiumLeggings.png", png()),
                Map.entry("assets/lootplusplus/textures/models/armor/shared_layer_2.png", png()),
                Map.entry("assets/lootplusplus/textures/blocks/example.stone_block.png", png())));
        var generated = LegacyBlockResourcePacks.generateAll(data, message -> {}).get("Legacy.zip");
        assertEquals(java.util.Set.of("example.dagger", "example.paladium_leggings", "example.stone_block"), generated.itemModels());
        var items = LegacyCustomItems.read(LegacyPackSource.read(data, "Legacy.zip"), generated.models());
        assertEquals(org.bukkit.Material.NETHERITE_SWORD, items.get("lootplusplus:example.dagger").material());
        assertNotNull(items.get("lootplusplus:example.stein_block").model());
        var leggings = items.get("lootplusplus:paladium.paladium_leggings");
        assertNotNull(leggings.model());
        assertTrue(generated.models().equipment().contains("example.paladium_leggings"));
    }
    @Test
    void mixesPacksWithCollidingLegacyModelPathsWithoutOverridingSponge() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        var texture = png();
        for (String name : List.of("A.zip", "B.zip")) {
            writeZip(folder.resolve(name), Map.of("drops.txt", text("ID=diamond\n"),
                    "assets/lucky/textures/blocks/lucky_block.png", texture,
                    "config/item_additions/generic_items.txt", text("same_orb_____Orb_____true\n"),
                    "assets/lootplusplus/textures/items/same_orb.png", texture));
        }
        var generated = LegacyBlockResourcePacks.generateAll(data, message -> {});
        var mixed = LegacyBlockResourcePacks.generateMixed(data, generated);
        assertNotNull(mixed);
        assertEquals(java.util.Set.of("A.zip", "B.zip"), mixed.blockModels());
        try (ZipFile zip = new ZipFile(mixed.resource().file().toFile())) {
            for (String name : generated.keySet()) {
                String namespace = LegacyBlockResourcePacks.mixedNamespace(name);
                String prefix = "assets/" + namespace + "/";
                assertNotNull(zip.getEntry(prefix + "items/lucky_block.json"));
                assertNotNull(zip.getEntry(prefix + "items/legacy/same_orb.json"));
                var blockModel = zip.getInputStream(zip.getEntry(prefix + "models/block/lucky_block.json")).readAllBytes();
                assertTrue(new String(blockModel, StandardCharsets.UTF_8).contains(namespace + ":block/luckyjump/"));
            }
            assertTrue(zip.stream().noneMatch(entry -> entry.getName().equals("assets/minecraft/models/block/sponge.json")));
        }
        assertEquals(mixed.resource().sha1(), LegacyBlockResourcePacks.generateMixed(data, generated).resource().sha1());
        assertEquals(List.of("A.zip", "B.zip"), LegacyPackSource.archives(data));
    }

    @Test
    void exportsOnlyTheTextureAndModernBlockFilesAndKeepsTheArchiveSelectable() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        byte[] texture = png();
        writeZip(folder.resolve("Shade 1.8.zip"), Map.of(
                "Shade/drops.txt", text("ID=diamond\n"),
                "Shade/plugin_init.txt", text("block_id=shade_block\n"),
                "Shade/assets/lucky/blockstates/shade_block.json", text("{\"variants\":{\"normal\":{\"model\":\"lucky:shade_block\"}}}"),
                "Shade/assets/lucky/models/block/shade_block.json", text("{\"parent\":\"block/cube_all\",\"textures\":{\"all\":\"lucky:blocks/different_name\"}}"),
                "Shade/assets/lucky/textures/blocks/different_name.png", texture,
                "Shade/assets/lucky/textures/blocks/unused.png", texture));
        writeZip(folder.resolve("Plain.zip"), Map.of("drops.txt", text("ID=apple\n")));

        var generated = LegacyBlockResourcePacks.generateAll(data, message -> {});
        assertEquals(List.of("Shade 1.8.zip"), List.copyOf(generated.keySet()));
        var pack = generated.get("Shade 1.8.zip");
        assertEquals(folder.resolve("Shade 1.8.zip.resource-pack/resource-pack.zip"), pack.file());
        try (ZipFile zip = new ZipFile(pack.file().toFile())) {
            assertNotNull(zip.getEntry("pack.mcmeta"));
            var model = new String(zip.getInputStream(zip.getEntry("assets/minecraft/models/block/sponge.json")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(model.contains("minecraft:block/cube_all"));
            assertArrayEquals(texture, zip.getInputStream(zip.getEntry("assets/katzegames/textures/block/luckyjump/lucky/different_name.png")).readAllBytes());
            assertTrue(zip.stream().noneMatch(entry -> entry.getName().contains("unused")));
        }
        assertEquals(List.of("Plain.zip", "Shade 1.8.zip"), LegacyPackSource.archives(data));
        assertEquals(pack.sha1(), LegacyBlockResourcePacks.generateAll(data, message -> {}).get("Shade 1.8.zip").sha1());
    }

    @Test
    void exportsForgeDefaultsAndPreservesTheVariantRotation() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        writeZip(folder.resolve("Forge.zip"), Map.of(
                "drops.txt", text("ID=diamond\n"),
                "assets/lucky/blockstates/lucky_ore.json", text("""
                        {"forge_marker":1,"defaults":{"model":"minecraft:cube_all","textures":{"all":"lucky:blocks/ore"}},
                        "variants":{"normal":[{"y":90,"uvlock":true}]}}
                        """),
                "assets/lucky/textures/blocks/ore.png", png()));
        var export = LegacyBlockResourcePacks.generateAll(data, message -> {}).get("Forge.zip");
        assertNotNull(export);
        try (ZipFile zip = new ZipFile(export.file().toFile())) {
            byte[] states = zip.getInputStream(zip.getEntry("assets/minecraft/blockstates/sponge.json")).readAllBytes();
            assertTrue(new String(states, StandardCharsets.UTF_8).contains("\"y\":90,\"uvlock\":true"));
        }
    }

    @Test
    void exportsDeclaredLootPlusPlusItemSpritesWithoutNeedingCustomBlockArt() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        byte[] texture = png();
        writeZip(folder.resolve("Items.zip"), Map.ofEntries(
                Map.entry("drops.txt", text("ID=lootplusplus:red_orb\n")),
                Map.entry("config/item_additions/generic_items.txt", text("red_orb_____Red Orb_____true\n")),
                Map.entry("config/item_additions/bows.txt", text("custom_bow_____Custom Bow_____20\n")),
                Map.entry("config/item_additions/chestplates.txt", text("eta_chestplate_____Eta Chestplate_____material\n")),
                Map.entry("config/block_additions/generic.txt", text("shade_block_____Shade Block_____rock\n")),
                Map.entry("assets/lootplusplus/textures/items/red_orb.png", texture),
                Map.entry("assets/lootplusplus/textures/items/eta_chestplate.png", texture),
                Map.entry("assets/lootplusplus/models/item/eta_chestplate.json", text("{\"display\":{\"thirdperson\":{\"rotation\":[-90,0,0]}}}")),
                Map.entry("assets/lootplusplus/textures/blocks/shade_block.png", texture),
                Map.entry("assets/lootplusplus/textures/items/custom_bow_standby.png", texture),
                Map.entry("assets/lootplusplus/textures/items/custom_bow_pulling_0.png", texture)));
        var export = LegacyBlockResourcePacks.generateAll(data, message -> {}).get("Items.zip");
        assertNotNull(export);
        assertEquals(java.util.Set.of("red_orb", "custom_bow", "shade_block", "eta_chestplate"), export.itemModels());
        try (ZipFile zip = new ZipFile(export.file().toFile())) {
            assertNotNull(zip.getEntry("assets/katzegames/items/legacy/red_orb.json"));
            assertArrayEquals(texture, zip.getInputStream(zip.getEntry("assets/katzegames/textures/item/legacy/red_orb.png")).readAllBytes());
            var bowModel = zip.getInputStream(zip.getEntry("assets/katzegames/items/legacy/custom_bow.json")).readAllBytes();
            assertTrue(new String(bowModel, StandardCharsets.UTF_8).contains("minecraft:using_item"));
            assertNotNull(zip.getEntry("assets/katzegames/models/item/legacy/custom_bow_pulling_0.json"));
            var blockModel = zip.getInputStream(zip.getEntry("assets/katzegames/models/item/legacy/shade_block.json")).readAllBytes();
            assertTrue(new String(blockModel, StandardCharsets.UTF_8).contains("minecraft:block/cube_all"));
            var armorModel = zip.getInputStream(zip.getEntry("assets/katzegames/models/item/legacy/eta_chestplate.json")).readAllBytes();
            assertFalse(new String(armorModel, StandardCharsets.UTF_8).contains("rotation"));
        }
    }

    private static byte[] png() throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return bytes.toByteArray();
    }

    @Test
    void generatesAnInvisibleCarrierOnlyForBlocksWithTransparentPixels() throws IOException {
        var directory = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        var opaqueImage = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(opaqueImage, "png", bytes);
        writeZip(directory.resolve("AnotherAddon.zip"), Map.of(
                "drops.txt", text("ID=lootplusplus:clear_crystal\n"),
                "config/block_additions/generic.txt", text("clear_crystal_____Clear Crystal_____rock\nsolid_crystal_____Solid Crystal_____rock\n"),
                "assets/lootplusplus/textures/blocks/clear_crystal.png", png(),
                "assets/lootplusplus/textures/blocks/solid_crystal.png", bytes.toByteArray()));
        var pack = LegacyBlockResourcePacks.generateAll(data, message -> {}).get("AnotherAddon.zip");
        assertEquals(java.util.Set.of("clear_crystal"), pack.models().transparentBlocks());
        try (var zip = new ZipFile(pack.file().toFile())) {
            assertNotNull(zip.getEntry("assets/minecraft/blockstates/waxed_oxidized_copper_grate.json"));
            assertNotNull(zip.getEntry("assets/katzegames/models/block/legacy_empty.json"));
        }
    }

    @Test
    void exportsWornArmorLayersSeparatelyFromHeldItemModels() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        byte[] texture = png();
        writeZip(folder.resolve("Armor.zip"), Map.of(
                "drops.txt", text("ID=lootplusplus:shade_chestplate\n"),
                "config/item_additions/chestplates.txt", text("shade_chestplate_____Shade Chestplate_____lootplusplus:shade_material_____lootplusplus:shade_layer_1\n"),
                "config/item_additions/leggings.txt", text("gamma_leggings_____Gamma Leggings_____diamond_____lootplusplus:gamma_layer:2\n"),
                "assets/lootplusplus/textures/models/armor/shade_layer_1.png", texture,
                "assets/lootplusplus/textures/models/armor/gamma_layer_2 .png", texture));
        var pack = LegacyBlockResourcePacks.generateAll(data, message -> {}).get("Armor.zip");
        assertNotNull(pack);
        assertTrue(pack.itemModels().isEmpty());
        try (var zip = new ZipFile(pack.file().toFile())) {
            var chest = zip.getEntry("assets/katzegames/equipment/legacy/shade_chestplate.json");
            var legs = zip.getEntry("assets/katzegames/equipment/legacy/gamma_leggings.json");
            assertNotNull(chest);
            assertNotNull(legs);
            assertTrue(new String(zip.getInputStream(chest).readAllBytes(), StandardCharsets.UTF_8).contains("\"humanoid\""));
            assertTrue(new String(zip.getInputStream(legs).readAllBytes(), StandardCharsets.UTF_8).contains("\"humanoid_leggings\""));
            assertArrayEquals(texture, zip.getInputStream(zip.getEntry(
                    "assets/katzegames/textures/entity/equipment/humanoid_leggings/legacy/lootplusplus/gamma_layer_2.png")).readAllBytes());
        }
    }

    private static byte[] text(String text) {return text.getBytes(StandardCharsets.UTF_8);}

    private static void writeZip(Path path, Map<String, byte[]> files) throws IOException {
        try (var output = new ZipOutputStream(Files.newOutputStream(path))) {
            for (var file : files.entrySet()) {
                output.putNextEntry(new ZipEntry(file.getKey()));
                output.write(file.getValue());
                output.closeEntry();
            }
        }
    }
}
