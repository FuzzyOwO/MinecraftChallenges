package gg.itzkatze.katze.luckyjump.loot.legacy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.nio.file.NoSuchFileException;

public final class LegacyPackSource {

    public static final String DIRECTORY = "luckyjump/overpowered";
    private static final String DROPS = "drops.txt";
    private static final int MAX_TABLE_BYTES = 8 * 1024 * 1024;

    private LegacyPackSource() {}

    record Table(String archive, byte[] content, Path location, String prefix, ZipFile assets) implements AutoCloseable {
        Table(String archive, byte[] content, Path location, String prefix) {this(archive, content, location, prefix, null);}

        Table openAssets() throws IOException {
            return archive.isEmpty() || assets != null ? this : new Table(archive, content, location, prefix, new ZipFile(location.toFile()));
        }

        @Override public void close() throws IOException {if (assets != null) assets.close();}

        List<String> assetNames() throws IOException {
            return names("assets/");
        }

        List<String> names(String directory) throws IOException {
            if (archive.isEmpty()) {
                Path folder = location.resolve(directory);
                if (!Files.isDirectory(folder)) return List.of();
                try (var paths = Files.walk(folder)) {
                    return paths.filter(Files::isRegularFile).map(path -> location.relativize(path).toString().replace('\\', '/')).toList();
                }
            }
            if (assets != null) return names(assets, directory);
            try (ZipFile zip = new ZipFile(location.toFile())) {return names(zip, directory);}
        }

        private List<String> names(ZipFile zip, String directory) {
            return zip.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(prefix + directory))
                    .map(entry -> entry.getName().substring(prefix.length())).toList();
        }

        byte[] asset(String name) throws IOException {
            if (archive.isEmpty()) {
                try (var input = Files.newInputStream(location.resolve(name))) {
                    return readTable(input);
                } catch (NoSuchFileException exception) {return null;}
            }
            if (assets != null) return asset(assets, name);
            try (ZipFile zip = new ZipFile(location.toFile())) {return asset(zip, name);}
        }

        private byte[] asset(ZipFile zip, String name) throws IOException {
            String path = prefix + name;
            ZipEntry entry = zip.getEntry(path);
            if (entry == null) {
                var candidates = zip.stream().filter(file -> file.getName().equalsIgnoreCase(path)).limit(2).toList();
                if (candidates.size() == 1) entry = candidates.getFirst();
            }
            if (entry == null && name.startsWith("assets/") && name.contains("_")) {
                var candidates = zip.stream().filter(file -> file.getName().replace(' ', '_').equalsIgnoreCase(path)).limit(2).toList();
                if (candidates.size() == 1) entry = candidates.getFirst();
            }
            if (entry == null || entry.isDirectory()) return null;
            try (var input = zip.getInputStream(entry)) {return readTable(input);}
        }
    }

    public static boolean isArchiveName(String name) {
        return name.length() > 4 && name.toLowerCase(Locale.ROOT).endsWith(".zip") && name.indexOf('/') < 0
                && name.indexOf('\\') < 0 && name.indexOf(':') < 0 && name.chars().noneMatch(Character::isISOControl);
    }

    public static List<String> archives(Path dataDirectory) throws IOException {
        Path folder = dataDirectory.resolve(DIRECTORY);
        if (Files.notExists(folder)) return List.of();
        try (var files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                    .filter(LegacyPackSource::isArchiveName)
                    .sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())).toList();
        }
    }

    // Null selects a single installed archive automatically. An empty string is the old loose-file layout.
    static Table read(Path dataDirectory, String selection) throws IOException {
        Path folder = dataDirectory.resolve(DIRECTORY);
        if (selection == null) {
            List<String> archives = archives(dataDirectory);
            if (archives.size() > 1) throw new IOException("Multiple archives in " + folder + "; select a pack in LuckyJump settings");
            selection = archives.isEmpty() ? "" : archives.getFirst();
        }
        if (selection.isEmpty()) {
            try (var input = Files.newInputStream(folder.resolve(DROPS))) {
                return new Table("", readTable(input), folder, "");
            }
        }
        if (!isArchiveName(selection)) throw new IOException("Invalid Lucky Block archive name");
        Path location = folder.resolve(selection);
        try (ZipFile zip = new ZipFile(location.toFile())) {
            List<? extends ZipEntry> candidates = zip.stream().filter(entry -> !entry.isDirectory())
                    .filter(entry -> entry.getName().equalsIgnoreCase(DROPS)).toList();
            if (candidates.isEmpty()) {
                candidates = zip.stream().filter(entry -> !entry.isDirectory())
                        .filter(entry -> {
                            String[] parts = entry.getName().split("/", -1);
                            return parts.length == 2 && !parts[0].isBlank() && !parts[0].startsWith(".")
                                    && parts[1].equalsIgnoreCase(DROPS);
                        }).toList();
            }
            if (candidates.size() != 1) throw new IOException(selection + " must contain a single drops.txt at its pack root");
            ZipEntry entry = candidates.getFirst();
            String prefix = entry.getName().substring(0, entry.getName().lastIndexOf('/') + 1);
            try (var input = zip.getInputStream(entry)) {
                return new Table(selection, readTable(input), location, prefix);
            }
        }
    }

    private static byte[] readTable(InputStream input) throws IOException {
        byte[] content = input.readNBytes(MAX_TABLE_BYTES + 1);
        if (content.length > MAX_TABLE_BYTES) throw new IOException("Legacy drops.txt exceeds 8 MiB");
        return content;
    }
}
