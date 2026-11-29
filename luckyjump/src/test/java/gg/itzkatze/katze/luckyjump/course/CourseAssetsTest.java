package gg.itzkatze.katze.luckyjump.course;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CourseAssetsTest {

    @TempDir
    Path root;

    @Test
    void rejectsSchematicPathEscapingRootBeforeReadingIt() throws Exception {
        Files.writeString(
                root.resolve("bad.json"), """
                        {"id":"bad","category":"START","schematic":"../outside.schem",
                         "entry":{"x":0,"y":1,"z":0},"exit":{"x":0,"y":1,"z":2},
                         "spawn":{"x":0,"y":1,"z":0},"fallThreshold":-5}
                        """
        );
        assertThrows(java.io.IOException.class, () -> CourseAssets.load(root));
    }

    @Test
    void unsafeConnectorReportsItsLocationAndCause() throws Exception {
        Path modules = ExampleAssets.installExamples(root).resolve("modules");
        Path metadata = modules.resolve("start/example.json");
        String json = Files.readString(metadata);
        json = json.replaceFirst("\\\"y\\\"\\s*:\\s*1", "\"y\": 0");
        Files.writeString(metadata, json);
        var error = assertThrows(java.io.IOException.class, () -> CourseAssets.load(modules));
        assertTrue(error.getMessage().contains("Unsafe entry"), error.getMessage());
        assertTrue(error.getMessage().contains("schematic dimensions"), error.getMessage());
    }

}
