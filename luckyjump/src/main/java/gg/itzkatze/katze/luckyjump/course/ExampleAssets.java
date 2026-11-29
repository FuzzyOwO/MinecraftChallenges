package gg.itzkatze.katze.luckyjump.course;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ExampleAssets {

    private ExampleAssets() {}

    public static Path installExamples(Path pluginData) throws IOException {
        Path examples = pluginData.resolve("luckyjump").resolve("examples");
        if (Files.exists(examples)) return examples;
        for (String category : List.of("start", "easy", "medium", "hard", "end")) {
            install(examples, "modules/" + category + "/example.json");
            install(examples, "modules/" + category + "/example.schem");
        }
        install(examples, "arenas/development.schem");
        return examples;
    }

    public static Path moduleRoot(Path pluginData) throws IOException {
        Path examples = installExamples(pluginData);
        Path custom = pluginData.resolve("luckyjump").resolve("modules");
        return Files.exists(custom) ? custom : examples.resolve("modules");
    }

    private static void install(Path root, String relative) throws IOException {
        Path target = root.resolve(relative);
        Files.createDirectories(target.getParent());
        if (Files.exists(target)) return;
        try (InputStream source = ExampleAssets.class.getResourceAsStream("/luckyjump/examples/" + relative)) {
            if (source == null) throw new IOException("Missing bundled LuckyJump example: " + relative);
            Files.copy(source, target);
        }
    }

}
