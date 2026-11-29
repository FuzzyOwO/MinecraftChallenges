package gg.itzkatze.katze.luckyjump.loot.legacy;

import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyWellsTest {

    @Test
    void mapsEveryOriginalWellBlockStateWithoutLookingUpDeprecatedMaterialIds() {
        for (int id : new int[]{4, 9, 20, 42, 72, 85}) {
            org.junit.jupiter.api.Assertions.assertNotNull(LegacyStructures.baseWellBlockData(id << 4));
        }
        assertEquals("minecraft:iron_block", LegacyStructures.baseWellBlockData(42 << 4));
        for (int data = 0; data < 4; data++) {
            org.junit.jupiter.api.Assertions.assertNotNull(LegacyStructures.baseWellBlockData((67 << 4) | data));
        }
    }
    @TempDir Path data;

    @Test
    void importsQuotedWishesAndUsesItsOwnBasinWhenTheWellAssetIsMissing() throws IOException {
        String source = """
                group(type=structure,ID=wishing_well;type=message,ID="Throw in a coin";type=command,ID="/give #pName gold_nugget 1 0 {display:{Name:\\"$6Coin\\"}}";type=block,ID=lucky:lucky_block,posY=#bPosY-3,NBTTag=(Drops=["group(type=message,ID=\\"A wish!\\";type=block,ID=air,posY='#'bPosY+3;type=entity,ID=PrimedTnt,NBTTag=(Fuse=50b,Motion='#'randLaunchMotion),posY='#'bPosY+7,amount=30;ID=diamond,amount=#rand(20,30),posY='#'bPosY+10,posOffset='#'circleOffset(2))"]))@luck=1
                """;
        var drops = LegacyLuckyBlockParser.parseBlockTable(source.getBytes(StandardCharsets.UTF_8));
        assertTrue(drops.issues().isEmpty());
        var action = drops.drops().getFirst().action();
        assertTrue(LegacyWells.matches(action));
        Path table = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY)).resolve("drops.txt");
        Files.writeString(table, source);
        var messages = new ArrayList<String>();
        var compiled = LegacyWells.compile(action, new LegacyStructures(LegacyPackSource.read(data, "")), messages::add,
                (id, damage) -> null, (id, damage) -> Material.DIAMOND, child -> context -> {}, Map.of(), "katzegames");
        assertNotNull(compiled);
        assertEquals(2, messages.size());
        assertTrue(messages.stream().anyMatch(message -> message.contains("basin")));
        assertTrue(messages.stream().anyMatch(message -> message.contains("TNT")));
        var plainCoin = LegacyLuckyBlockParser.parseBlockTable(
                source.replaceFirst("/give #pName gold_nugget 1 0 [^;]*", "/give #pName gold_nugget\"").getBytes(StandardCharsets.UTF_8));
        assertTrue(plainCoin.issues().isEmpty());
        assertTrue(LegacyWells.matches(plainCoin.drops().getFirst().action()));
    }

    @Test
    void registersComplexWishUnderTheSameIdWhenTheArchiveIsReloaded() throws IOException {
        Path table = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY)).resolve("drops.txt");
        Files.writeString(table, """
                group(type=structure,ID=wishing_well;type=command,ID="/give #pName gold_nugget";type=block,ID=lucky:lucky_block,posY=#bPosY-3,NBTTag=(Drops=["group(type=block,ID=beacon;type=entity,ID=Slime,NBTTag=(Size=2),amount=6)"]))
                """);
        var first = OverpoweredLuckyDrops.load(data, null, item -> true, block -> true);
        var reloaded = OverpoweredLuckyDrops.load(data, null, item -> true, block -> true);
        assertEquals(0, first.skipped());
        assertEquals(1, first.wishes().size());
        assertEquals(first.wishes().keySet(), reloaded.wishes().keySet());
    }

    @Test
    void readsOnlyTheWellAssetFromTheOperatorSuppliedBaseArchive() throws IOException {
        Path folder = Files.createDirectories(data.resolve(LegacyPackSource.DIRECTORY));
        assertNull(LegacyStructures.readBaseWell(folder));
        var drawing = new ByteArrayOutputStream();
        var box = CompoundBinaryTag.builder().putShort("Width", (short) 1).putShort("Length", (short) 1).putShort("Height", (short) 3)
                .putString("Materials", "Alpha").putByteArray("Blocks", new byte[3]).putByteArray("Data", new byte[3]).build();
        BinaryTagIO.writer().write(box, drawing, BinaryTagIO.Compression.GZIP);
        Path base = Files.createDirectories(folder.resolve("legacy-base")).resolve("lucky-block-forge-1.8.9-2.0.jar");
        byte[] config = zip("structures/other/wishing_well.schematic", drawing.toByteArray());
        Files.write(base, zip("mod/lucky/default_config.zip", config));
        assertArrayEquals(drawing.toByteArray(), LegacyStructures.readBaseWell(folder));
        assertTrue(LegacyPackSource.archives(data).isEmpty());
        Files.writeString(folder.resolve("drops.txt"), "ID=diamond\n");
        var structures = new LegacyStructures(LegacyPackSource.read(data, ""));
        assertNotNull(structures.resolve("wishing_well"));
    }

    private static byte[] zip(String name, byte[] payload) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(payload);
        }
        return buffer.toByteArray();
    }
}
