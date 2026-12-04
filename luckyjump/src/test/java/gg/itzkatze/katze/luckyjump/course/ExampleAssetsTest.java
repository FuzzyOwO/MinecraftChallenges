package gg.itzkatze.katze.luckyjump.course;

import gg.itzkatze.katze.luckyjump.arena.ArenaCatalog;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpWorlds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExampleAssetsTest {

    @TempDir
    Path root;

    @Test
    void customModulesTakePriorityOverBundledExamples() throws Exception {
        Path custom = root.resolve("luckyjump/modules");
        Files.createDirectories(custom);
        assertEquals(custom, ExampleAssets.moduleRoot(root));
    }

    @Test
    void deletedExampleModulesAreNotRestored() throws Exception {
        Path examples = ExampleAssets.installExamples(root);
        Path metadata = examples.resolve("modules/medium/example.json");
        Path schematic = examples.resolve("modules/medium/example.schem");
        Files.delete(metadata);
        Files.delete(schematic);
        ExampleAssets.moduleRoot(root);
        assertFalse(Files.exists(metadata));
        assertFalse(Files.exists(schematic));
    }

    @Test
    void bundledExamplesLoadAndPlanWithoutOverwritingInstalledFiles() throws Exception {
        Path examples = ExampleAssets.installExamples(root);
        CourseAssets assets = CourseAssets.load(examples.resolve("modules"));
        for (ModuleDefinition.Category category : ModuleDefinition.Category.values()) assertFalse(assets.pools().get(category).isEmpty());
        CoursePlan plan = CoursePlanner.plan(new CourseDefinition(1, 1, 1), assets.pools(), new Random(1));
        assertEquals(5, plan.placements().size());
        assertFalse(plan.checkpoints().isEmpty());
        assertFalse(plan.finishes().isEmpty());
        assertFalse(plan.luckyBlocks().isEmpty());
        assertDoesNotThrow(() -> LuckyJumpWorlds.validate(plan, 16, ArenaCatalog.development()));
        assertThrows(IllegalArgumentException.class, () -> LuckyJumpWorlds.validate(plan, 17, ArenaCatalog.development()));
        Path customized = examples.resolve("modules/easy/example.json");
        Files.writeString(customized, "custom");
        ExampleAssets.installExamples(root);
        assertEquals("custom", Files.readString(customized));
    }

}
