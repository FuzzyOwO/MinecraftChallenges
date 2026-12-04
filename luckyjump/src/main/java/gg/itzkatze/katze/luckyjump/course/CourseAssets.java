package gg.itzkatze.katze.luckyjump.course;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.itzkatze.katze.schematic.SpongeSchematic;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class CourseAssets {

    private final Map<ModuleDefinition.Category, List<ModuleDefinition>> pools;

    private CourseAssets(Map<ModuleDefinition.Category, List<ModuleDefinition>> pools) {this.pools = Map.copyOf(pools);}

    public static CourseAssets load(Path root) throws IOException {
        Path base = root.toRealPath();
        Map<ModuleDefinition.Category, List<ModuleDefinition>> pools = new EnumMap<>(ModuleDefinition.Category.class);
        Set<String> ids = new HashSet<>();
        List<Path> definitions;
        try (Stream<Path> paths = Files.walk(base)) {
            definitions = paths.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        }
        for (Path definition : definitions) {
            try {
                if (!definition.toRealPath().startsWith(base)) throw new IOException("Metadata path escapes asset directory: " + definition);
                JsonObject json = JsonParser.parseString(Files.readString(definition)).getAsJsonObject();
                String id = requiredString(json, "id");
                if (!ids.add(id)) throw new IOException("Duplicate module ID: " + id);
                ModuleDefinition.Category category = ModuleDefinition.Category.valueOf(requiredString(json, "category").toUpperCase(Locale.ROOT));
                Path relative = Path.of(requiredString(json, "schematic"));
                if (relative.isAbsolute()) throw new IOException("Absolute schematic path is not allowed");
                Path path = definition.getParent().resolve(relative).normalize();
                if (!path.startsWith(base)) throw new IOException("Schematic path escapes asset directory: " + path);
                path = path.toRealPath();
                if (!path.startsWith(base)) throw new IOException("Schematic path escapes asset directory: " + path);
                SpongeSchematic schematic;
                try (InputStream input = Files.newInputStream(path)) {schematic = SpongeSchematic.read(input);}
                ModuleDefinition.Point entry = point(json, "entry");
                ModuleDefinition.Point spawn = json.has("spawn") ? point(json, "spawn") : entry;
                ModuleDefinition module = new ModuleDefinition(id, category, path, schematic, entry, point(json, "exit"), spawn, integer(json, "fallThreshold"));
                pools.computeIfAbsent(category, ignored -> new ArrayList<>()).add(module);
            } catch (RuntimeException exception) {throw new IOException("Invalid module metadata " + definition + ": " + exception.getMessage(), exception);}
        }
        pools.replaceAll((category, modules) -> List.copyOf(modules));
        return new CourseAssets(pools);
    }

    private static String requiredString(JsonObject json, String name) {
        JsonElement value = json.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank()) throw new IllegalArgumentException(
                "Missing " + name);
        return value.getAsString();
    }

    private static int integer(JsonObject json, String name) {
        JsonElement value = json.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("Missing " + name);
        return value.getAsBigDecimal().intValueExact();
    }

    private static ModuleDefinition.Point point(JsonObject json, String name) {
        JsonElement value = json.get(name);
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("Missing " + name);
        JsonObject point = value.getAsJsonObject();
        return new ModuleDefinition.Point(integer(point, "x"), integer(point, "y"), integer(point, "z"));
    }

    public Map<ModuleDefinition.Category, List<ModuleDefinition>> pools() {return pools;}

}
