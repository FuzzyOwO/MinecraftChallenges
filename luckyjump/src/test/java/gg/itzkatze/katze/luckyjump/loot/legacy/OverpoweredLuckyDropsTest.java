package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OverpoweredLuckyDropsTest {

    @TempDir Path data;

    @Test
    void opensWrappedZipAndRequiresASelectionWithMultiplePacks() throws IOException {
        Path folder = Files.createDirectories(data.resolve("luckyjump/overpowered"));
        archive(folder.resolve("first.zip"), "First Pack/drops.txt", "ID=diamond\n");
        assertEquals("first.zip", OverpoweredLuckyDrops.load(data, null, m -> true, m -> true).archive());
        archive(folder.resolve("second.zip"), "drops.txt", "ID=emerald\n");
        assertThrows(IOException.class, () -> OverpoweredLuckyDrops.load(data, null, m -> true, m -> true));
        var selected = OverpoweredLuckyDrops.load(data, "second.zip", m -> true, m -> true);
        assertEquals("second.zip", selected.archive());
        assertEquals(1, selected.drops().entries().size());
        assertThrows(IOException.class, () -> OverpoweredLuckyDrops.load(data, "../first.zip", m -> true, m -> true));
    }

    @Test
    void keepsSupportedChestLootAndReportsAdjustedEvents() throws IOException {
        Path table = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("drops.txt");
        Files.writeString(table, """
                group(type=sound,ID=entity.ghast.hurt,volume=80;type=command,ID="setblock ~ ~ ~ chest 0 replace {Items:[{id:57,Slot:0,Count:2},{id:mod:magic,Slot:1,Count:1}]}")
                """);
        var loaded = OverpoweredLuckyDrops.load(data, null, m -> true, m -> true);
        assertEquals(0, loaded.skipped());
        assertEquals(List.of("drops.txt:1 Capped legacy sound volume at 16", "drops.txt:1 Omitted unsupported chest item mod:magic"), loaded.diagnostics());
    }

    private static void archive(Path file, String entry, String drops) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(drops.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    @Test
    void loadsAReferencedSchematicFromTheSameArchiveAndTracksItsContent() throws IOException {
        Path file = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("Structures.zip");
        writeStructurePack(file, 1);
        var loaded = OverpoweredLuckyDrops.load(data, null, m -> true, m -> true);
        assertEquals(0, loaded.skipped());
        assertEquals(List.of("drops.txt:1"), loaded.drops().entries().stream().map(drop -> drop.id()).toList());
        writeStructurePack(file, 2);
        assertNotEquals(loaded.fingerprint(), OverpoweredLuckyDrops.load(data, null, m -> true, m -> true).fingerprint());
    }

    private static void writeStructurePack(Path file, int height) throws IOException {
        var contents = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(CompoundBinaryTag.builder().putString("Materials", "Alpha").putShort("Width", (short) 1)
                .putShort("Height", (short) height).putShort("Length", (short) 1).putByteArray("Blocks", new byte[height])
                .putByteArray("Data", new byte[height]).build(), contents, BinaryTagIO.Compression.GZIP);
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("Wrapped/drops.txt"));
            zip.write("type=structure,ID=house\n".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("Wrapped/structures.txt"));
            zip.write("ID=house,file=test.schematic\n".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("Wrapped/structures/rooms/test.schematic"));
            zip.write(contents.toByteArray());
        }
    }

    @Test
    void queuesDelayedActionsInServerTicks() throws IOException {
        Path table = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("drops.txt");
        Files.writeString(table, "type=nothing,delay=0.25\n");
        var outcome = OverpoweredLuckyDrops.load(data).drops().entries().getFirst();
        List<Long> scheduled = new ArrayList<>();
        outcome.apply(new LuckyDropContext(UUID.randomUUID(), null, null, new Random(1), null, (ticks, task) -> {
            scheduled.add(ticks);
            task.run();
        }));
        assertEquals(List.of(5L), scheduled);
    }

    @Test
    void compilesRandomGroupsAndScopedLegacyActions() throws IOException {
        Path table = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("drops.txt");
        Files.writeString(table, """
                group:#rand(1,2):(ID=apple;ID=diamond;ID=iron_ingot)@chance=1,
                group(type=command,ID="gamerule commandBlockOutput false";type=block,ID=air;type=particle,ID=happyVillager)
                ID=gold_ingot,Damage=0,amount=#rand=(2,4)
                type=block,ID=chest,tileEntity=(Items=#chestDungeonChest)
                type=block,ID=chest,tileEntity=(Items=#chest(contents=[(id=diamond,maxAmount=4,weight=10)],maxTotalAmount=12))
                group(NBTTag=(Block=sand);NBTTag=(Block=gravel)),type=entity,ID=FallingSand
                """);
        var loaded = OverpoweredLuckyDrops.load(data, null, material -> true, material -> true);
        assertEquals(0, loaded.skipped());
        assertEquals(6, loaded.drops().entries().size());
    }

    @Test
    void importsLegacyActionAliasesAndCommonEffectPayloads() throws IOException {
        Path table = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("drops.txt");
        Files.writeString(table, """
                type=item,id=apple,minAmount=1,maxAmount=3)@cance=1
                group(type=explosion,radius=10,fire=true;type=particle,ID=2002,damage=4,particleAmount=20)
                type=entity,ID=Rabbit,NBTTag=(RabbitType=99,Age=-100)
                type=entity,ID=Item,NBTTag=(Item=(id=diamond),Riding=(id=Pig,Saddle=1))
                """);
        var loaded = OverpoweredLuckyDrops.load(data, null, material -> true, material -> true);
        assertEquals(4, loaded.drops().entries().size());
        assertEquals(0, loaded.skipped());
    }

    @Test
    void compilesLocalEventSequencesAndRejectsServerCommands() throws IOException {
        Path table = Files.createDirectories(data.resolve("luckyjump/overpowered")).resolve("drops.txt");
        Files.writeString(table, """
                group(type=command,ID="fill ~-1 ~ ~-1 ~1 ~2 ~1 web",delay=0.25;type=command,ID="playsound random.break @a ~ ~ ~";type=message,ID="Trap!")
                group:1:(type=entity,ID=Pig;type=entity,ID=Zombie)
                type=command,ID="setblock 0 64 0 stone"
                type=command,ID="op #pName"
                """);
        var loaded = OverpoweredLuckyDrops.load(data, null, m -> true, m -> true);
        assertEquals(List.of("drops.txt:1", "drops.txt:2"), loaded.drops().entries().stream().map(drop -> drop.id()).toList());
        assertEquals(2, loaded.skipped());
        assertEquals(List.of("drops.txt:3 Commands require coordinates relative to the lucky block", "drops.txt:4 Unsupported legacy command op"), loaded.diagnostics());
    }

    @Test
    void readsOverpoweredItemMetadata() {
        var metadata = LegacyItemMetadata.parse("""
                (display=(Name="Old Sword",Lore=["One, two","Three"]),Unbreakable=true,ench=[(id=16,lvl=10)],\
                AttributeModifiers=[(AttributeName=generic.attackDamage,Amount=1000000D,Operation=0)])""");
        assertEquals("Old Sword", metadata.name());
        assertEquals(List.of("One, two", "Three"), metadata.lore());
        org.junit.jupiter.api.Assertions.assertTrue(metadata.unbreakable());
        assertEquals(List.of(new LegacyItemMetadata.Enchant("sharpness", 10)), metadata.enchants());
        assertEquals(List.of(new LegacyItemMetadata.Stat("attack_damage", 1_000_000, 0)), metadata.stats());
    }

    @Test
    void recognizesLegacyEnchantPoolsAndNestedIntegerChoices() {
        var metadata = LegacyItemMetadata.parse("(ench=[#luckyBowEnchantments,(id=#randList(16,17),lvl=#rand(3,5))])");
        var random = new Random(4);
        var roll = metadata.enchantPools().getFirst().roll(random);
        org.junit.jupiter.api.Assertions.assertTrue(roll.size() >= 3 && roll.size() <= 5);
        assertEquals(roll.size(), new java.util.HashSet<>(roll).size());
        var variants = LegacyVanillaMaterials.variants("#randList(#rand(2,4),8)", Integer::parseInt);
        assertEquals(List.of(2, 3, 4, 8), variants.values());
        assertEquals(84, LegacyVanillaMaterials.variants("#randPotionDamage", Integer::parseInt).values().size());
    }

    @Test
    void loadsExternalBlockTableAndSkipsUnsupportedOutcomes() throws IOException {
        assertThrows(IOException.class, () -> OverpoweredLuckyDrops.load(data));
        Path pack = Files.createDirectories(data.resolve("luckyjump/overpowered"));
        Path table = pack.resolve("drops.txt");
        Files.writeString(table, """
                ID=iron_sword,NBTTag=(display=(Name="Old Sword"),ench=[(id=16,lvl=10)])@chance=0.5
                group(ID=diamond,amount=#rand(1,4);type=particle,ID=cloud)
                group(ID=apple;type=command,ID="say unsupported")
                type=fill,ID=diamond_block,size=(3,3,3)
                """);
        var loaded = OverpoweredLuckyDrops.load(data, null, material -> true, material -> true);
        assertEquals(List.of("drops.txt:1", "drops.txt:2", "drops.txt:4"), loaded.drops().entries().stream().map(drop -> drop.id()).toList());
        assertEquals(1, loaded.skipped());
        Files.writeString(table, "ID=emerald\n");
        assertNotEquals(loaded.fingerprint(), OverpoweredLuckyDrops.load(data, null, material -> true, material -> true).fingerprint());
        Files.writeString(table, "type=command,ID=unsupported\n");
        assertThrows(IOException.class, () -> OverpoweredLuckyDrops.load(data));
    }
}
