import com.google.gson.GsonBuilder;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyLuckyBlockParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ImportLegacyLuckyBlocks {

    private ImportLegacyLuckyBlocks() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: ImportLegacyLuckyBlocks <pack-directory> <output-json>");
        Path pack = Path.of(args[0]);
        var catalog = LegacyLuckyBlockParser.parse(pack);
        Path output = Path.of(args[1]).toAbsolutePath();
        if (Files.exists(output)) {
            for (String table : catalog.tables().keySet()) {
                if (Files.isSameFile(output, pack.resolve(table))) {
                    throw new IOException("Output would overwrite a source drop table: " + output);
                }
            }
        }
        Files.createDirectories(output.getParent());
        try (var writer = Files.newBufferedWriter(output)) {
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(catalog, writer);
            writer.newLine();
        }
        int imported = catalog.tables().values().stream().mapToInt(List::size).sum();
        System.out.printf("Imported %d drops across %d tables into %s%n", imported, catalog.tables().size(), output);
        for (var issue : catalog.issues()) {
            System.err.printf("%s:%d-%d: %s%n", issue.file(), issue.line(), issue.lastLine(), issue.message());
        }
    }
}
