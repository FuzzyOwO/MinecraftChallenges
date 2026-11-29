package gg.itzkatze.katze.luckyjump.course;

import gg.itzkatze.katze.schematic.SpongeSchematic;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoursePlannerTest {

    private ModuleDefinition module(String id, ModuleDefinition.Category category) throws Exception {
        CompoundBinaryTag tag = CompoundBinaryTag.builder().putInt("Version", 2).putInt("DataVersion", 5023)
                .putShort("Width", (short) 1).putShort("Height", (short) 3).putShort("Length", (short) 2)
                .put(
                        "Palette", CompoundBinaryTag
                                .builder()
                                .putInt("minecraft:stone", 0)
                                .putInt("minecraft:air", 1)
                                .putInt("minecraft:heavy_weighted_pressure_plate", 2)
                                .build()
                )
                .putByteArray("BlockData", new byte[]{0, 0, 1, (byte) (category == ModuleDefinition.Category.END ? 2 : 1), 1, 1}).build();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(tag, bytes, BinaryTagIO.Compression.GZIP);
        return new ModuleDefinition(
                id, category, Path.of(id + ".schem"), SpongeSchematic.read(new ByteArrayInputStream(bytes.toByteArray())),
                new ModuleDefinition.Point(0, 1, 0), new ModuleDefinition.Point(0, 1, 2), new ModuleDefinition.Point(0, 1, 0), -5
        );
    }

    @Test
    void selectsRepeatedModulesDeterministicallyAndConnectsAnchors() throws Exception {
        Map<ModuleDefinition.Category, List<ModuleDefinition>> pools = new EnumMap<>(ModuleDefinition.Category.class);
        for (ModuleDefinition.Category category : ModuleDefinition.Category.values()) pools.put(category, List.of(module(category.name(), category)));
        CoursePlan first = CoursePlanner.plan(new CourseDefinition(3, 2, 1), pools, new Random(7));
        CoursePlan second = CoursePlanner.plan(new CourseDefinition(3, 2, 1), pools, new Random(7));
        assertEquals(8, first.placements().size());
        assertEquals(first.placements(), second.placements());
        for (int i = 1; i < first.placements().size(); i++) assertEquals(first.placements().get(i - 1).exit(), first.placements().get(i).entry());
        assertEquals(8, first.placements().stream().map(CoursePlan.Placement::occurrence).distinct().count());
        List<CoursePlanner.SavedPlacement> saved = CoursePlanner.save(first);
        CoursePlan restored = CoursePlanner.restore(new CourseDefinition(3, 2, 1), pools, saved);
        assertEquals(first.placements(), restored.placements());
        List<CoursePlanner.SavedPlacement> altered = new ArrayList<>(saved);
        CoursePlanner.SavedPlacement firstPlacement = altered.getFirst();
        altered.set(0, new CoursePlanner.SavedPlacement(firstPlacement.moduleId(), new ModuleDefinition.Point(8, 9, 10), firstPlacement.fingerprint()));
        assertThrows(IllegalArgumentException.class, () -> CoursePlanner.restore(new CourseDefinition(3, 2, 1), pools, altered));
        altered.set(0, new CoursePlanner.SavedPlacement(firstPlacement.moduleId(), firstPlacement.offset(), "wrong"));
        assertThrows(IllegalArgumentException.class, () -> CoursePlanner.restore(new CourseDefinition(3, 2, 1), pools, altered));
        pools.remove(ModuleDefinition.Category.EASY);
        assertThrows(IllegalArgumentException.class, () -> CoursePlanner.plan(new CourseDefinition(1, 0, 0), pools, new Random(1)));
    }

}
