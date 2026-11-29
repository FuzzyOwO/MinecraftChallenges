package gg.itzkatze.katze.luckyjump.loot.legacy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class LegacyBlockResourcePacks {

    private static final Pattern BLOCKSTATE = Pattern.compile("assets/([a-z0-9_.-]+)/blockstates/([a-z0-9_.-]+)\\.json");
    private static final Pattern BLOCK_TEXTURE = Pattern.compile("assets/([a-z0-9_.-]+)/textures/blocks?/([a-z0-9_.-]+)\\.png");
    private static final Pattern LOCATION = Pattern.compile("(?:([a-z0-9_.-]+):)?([a-z0-9_.-]+(?:/[a-z0-9_.-]+)*)");
    private static final byte[] PNG_SIGNATURE = HexFormat.of().parseHex("89504e470d0a1a0a");
    private static final Set<String> VANILLA_PARENTS = Set.of("cube", "cube_all", "cube_bottom_top", "cube_column", "cube_top", "orientable", "orientable_with_bottom");

    private LegacyBlockResourcePacks() {}

    public record Models(Set<String> item, Set<String> equipment, Set<String> transparentBlocks, String namespace) {
        public static final Models EMPTY = new Models(Set.of(), Set.of());
        public Models(Set<String> item, Set<String> equipment, Set<String> transparentBlocks) {
            this(item, equipment, transparentBlocks, "katzegames");
        }
        public Models(Set<String> item, Set<String> equipment) {this(item, equipment, Set.of());}
        public Models inNamespace(String namespace) {return new Models(item, equipment, transparentBlocks, namespace);}
    }

    public record Mixed(Generated resource, Set<String> blockModels) {}

    public static String mixedNamespace(String archive) {
        return "katzegames_lj_" + UUID.nameUUIDFromBytes(utf8(archive)).toString().replace("-", "");
    }

    public static Mixed generateMixed(Path dataDirectory, Map<String, Generated> generated) throws IOException {
        if (generated.isEmpty()) return null;
        var output = new LinkedHashMap<String, byte[]>();
        var blockModels = new java.util.HashSet<String>();
        long totalBytes = 0;
        for (String archive : generated.keySet().stream().sorted().toList()) {
            String namespace = mixedNamespace(archive);
            try (var pack = new ZipFile(generated.get(archive).file().toFile())) {
                for (var entry : pack.stream().filter(e -> !e.isDirectory()).toList()) {
                    String path = entry.getName();
                    boolean sponge = path.equals("assets/minecraft/models/block/sponge.json");
                    boolean carrier = path.equals("assets/minecraft/blockstates/waxed_oxidized_copper_grate.json");
                    if (!sponge && !carrier && !path.startsWith("assets/katzegames/")) continue;
                    byte[] data;
                    try (var input = pack.getInputStream(entry)) {data = input.readNBytes(32 * 1024 * 1024 + 1);}
                    totalBytes += data.length;
                    if (data.length > 32 * 1024 * 1024 || totalBytes > 128 * 1024 * 1024L) throw new IOException("Mixed LuckyJump pack exceeds its size limit");
                    if (path.endsWith(".json")) data = utf8(new String(data, StandardCharsets.UTF_8).replace("\"katzegames:", "\"" + namespace + ":"));
                    if (sponge) {
                        blockModels.add(archive);
                        output.put("assets/" + namespace + "/models/block/lucky_block.json", data);
                        output.put("assets/" + namespace + "/items/lucky_block.json",
                                utf8("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"" + namespace + ":block/lucky_block\"}}"));
                    } else {
                        output.putIfAbsent(path.replace("assets/katzegames/", "assets/" + namespace + "/"), data);
                    }
                }
            }
        }
        if (output.isEmpty()) return null;
        output.put("pack.mcmeta", metadata("Random per block"));
        Path file = dataDirectory.resolve(LegacyPackSource.DIRECTORY).resolve("random.resource-pack/resource-pack.zip");
        return new Mixed(save(file, output, Models.EMPTY), Set.copyOf(blockModels));
    }

    public record Generated(Path file, String sha1, Models models) {
        public Generated(Path file, String sha1) {this(file, sha1, Models.EMPTY);}
        public Generated(Path file, String sha1, Set<String> itemModels) {this(file, sha1, new Models(itemModels, Set.of()));}
        public Set<String> itemModels() {return models.item();}
    }

    public static Map<String, Generated> generateAll(Path dataDirectory, Consumer<String> warning) throws IOException {
        Map<String, Generated> results = new LinkedHashMap<>();
        for (String archive : LegacyPackSource.archives(dataDirectory)) {
            try (var source = LegacyPackSource.read(dataDirectory, archive).openAssets()) {
                Generated generated = generate(source);
                if (generated != null) results.put(archive, generated);
            } catch (IOException | RuntimeException exception) {
                warning.accept("LuckyJump could not generate the resource pack for " + archive + " (" + exception.getMessage() + ")");
            }
        }
        return Map.copyOf(results);
    }

    private static Generated generate(LegacyPackSource.Table source) throws IOException {
        List<String> assetNames = source.assetNames();
        if (assetNames.isEmpty()) return null;
        Resource block = blockId(source, assetNames);
        Map<String, byte[]> output = new LinkedHashMap<>();
        if (block != null) output.putAll(blockAssets(source, block));
        var definitions = LegacyCustomItems.read(source, Models.EMPTY);
        var transparentBlocks = new java.util.HashSet<String>();
        var models = new Models(LegacyItemArt.append(source, definitions, output, transparentBlocks),
                LegacyArmor.export(source, definitions, output), Set.copyOf(transparentBlocks));
        if (output.isEmpty()) return null;
        output.put("pack.mcmeta", metadata(source.archive()));
        Path file = source.location().resolveSibling(source.archive() + ".resource-pack").resolve("resource-pack.zip");
        return save(file, output, models);
    }

    private static Generated save(Path file, Map<String, byte[]> output, Models models) throws IOException {
        byte[] zip = zip(output);
        write(file, zip);
        try {return new Generated(file, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(zip)), models);}
        catch (NoSuchAlgorithmException exception) {throw new IllegalStateException(exception);}
    }

    private static Map<String, byte[]> blockAssets(LegacyPackSource.Table source, Resource block) throws IOException {
        Model model = model(source, block);
        JsonElement rawTextures = model.data().get("textures");
        if (rawTextures == null || !rawTextures.isJsonObject()) return Map.of();
        JsonObject textures = rawTextures.getAsJsonObject();
        if (textures.size() > 32) throw new IOException("Block model has too many texture references");
        Map<String, byte[]> output = new LinkedHashMap<>();
        long assetBytes = 0;
        for (var entry : textures.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            String reference = entry.getValue().getAsString();
            if (reference.startsWith("#")) continue;
            Resource texture = resource(reference, block.namespace());
            String directory = "assets/" + texture.namespace() + "/textures/";
            String path = directory + texture.path() + ".png";
            byte[] bytes = source.asset(path);
            if (bytes == null && !texture.path().contains("/")) {
                path = directory + "blocks/" + texture.path() + ".png";
                bytes = source.asset(path);
            }
            if (bytes == null && texture.path().startsWith("blocks/")) {
                path = directory + "block/" + texture.path().substring(7) + ".png";
                bytes = source.asset(path);
            }
            if (bytes == null) {
                if (model.fallback()) return Map.of();
                if (texture.namespace().equals("minecraft") || !reference.contains(":")) {
                    entry.setValue(new JsonPrimitive("minecraft:" + texture.path().replaceFirst("^blocks/", "block/")));
                    continue;
                }
                throw new IOException("Missing block texture " + reference);
            }
            if (!Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE)) throw new IOException("Invalid PNG header for " + reference);
            String target = "block/luckyjump/" + texture.namespace() + "/" + texture.path().replaceFirst("^blocks?/", "");
            String png = "assets/katzegames/textures/" + target + ".png";
            if (output.putIfAbsent(png, bytes) == null) {
                byte[] animation = source.asset(path + ".mcmeta");
                if (animation != null) output.put(png + ".mcmeta", animation);
                assetBytes += bytes.length + (animation == null ? 0 : animation.length);
                if (assetBytes > 32 * 1024 * 1024L) throw new IOException("Block textures exceed 32 MiB");
            } else if (!Arrays.equals(output.get(png), bytes)) {
                throw new IOException("Conflicting block textures for " + reference);
            }
            entry.setValue(new JsonPrimitive("katzegames:" + target));
        }
        if (output.isEmpty()) return Map.of();
        output.put("assets/minecraft/models/block/sponge.json", utf8(model.data().toString()));
        if (model.state().size() > 1) {
            JsonObject state = new JsonObject();
            JsonObject variants = new JsonObject();
            variants.add("", model.state());
            state.add("variants", variants);
            output.put("assets/minecraft/blockstates/sponge.json", utf8(state.toString()));
        }
        return output;
    }

    private static Resource blockId(LegacyPackSource.Table source, List<String> assets) throws IOException {
        byte[] init = source.asset("plugin_init.txt");
        if (init != null) {
            for (String line : LegacyLuckyBlockParser.decodeLines(init)) {
                String[] field = line.split("=", 2);
                if (field.length != 2 || !field[0].strip().equals("block_id")) continue;
                Resource configured = resource(field[1].strip(), "lucky");
                if (field[1].contains(":")) return configured;
                var matches = assets.stream().map(BLOCKSTATE::matcher).filter(matcher -> matcher.matches() && matcher.group(2).equals(configured.path()))
                        .map(matcher -> new Resource(matcher.group(1), matcher.group(2))).distinct().toList();
                return matches.size() == 1 ? matches.getFirst() : configured;
            }
        }
        var matches = assets.stream().map(BLOCKSTATE::matcher).filter(matcher -> matcher.matches() && matcher.group(2).contains("lucky"))
                .map(matcher -> new Resource(matcher.group(1), matcher.group(2))).distinct().toList();
        if (matches.size() > 1) throw new IOException("Multiple lucky-block models. Specify block_id in plugin_init.txt");
        if (!matches.isEmpty()) return matches.getFirst();
        var textures = assets.stream().map(BLOCK_TEXTURE::matcher).filter(matcher -> matcher.matches() && matcher.group(2).contains("lucky"))
                .map(matcher -> new Resource(matcher.group(1), matcher.group(2))).distinct().toList();
        return textures.size() == 1 ? textures.getFirst() : null;
    }

    private static Model model(LegacyPackSource.Table source, Resource block) throws IOException {
        byte[] states = source.asset("assets/" + block.namespace() + "/blockstates/" + block.path() + ".json");
        Resource model = block;
        JsonObject defaults = new JsonObject();
        JsonObject variant = new JsonObject();
        if (states != null) {
            JsonObject blockstate = json(states);
            if (blockstate.has("defaults")) defaults = blockstate.getAsJsonObject("defaults");
            JsonObject variants = blockstate.getAsJsonObject("variants");
            if (variants == null && defaults.isEmpty()) throw new IOException("Unsupported multipart legacy blockstate");
            if (variants != null) {
                JsonElement selected = variants.get("normal");
                if (selected == null) selected = variants.get("");
                if (selected == null && variants.size() == 1) selected = variants.entrySet().iterator().next().getValue();
                if (selected != null && selected.isJsonArray() && selected.getAsJsonArray().size() == 1) selected = selected.getAsJsonArray().get(0);
                if (selected == null || !selected.isJsonObject()) throw new IOException("Missing a single legacy block model");
                variant = selected.getAsJsonObject();
            }
            JsonElement reference = variant.has("model") ? variant.get("model") : defaults.get("model");
            if (reference != null) model = resource(reference.getAsString(), block.namespace());
        }
        String path = model.path().startsWith("block/") ? model.path() : "block/" + model.path();
        byte[] bytes = source.asset("assets/" + model.namespace() + "/models/" + path + ".json");
        JsonObject result;
        boolean fallback = false;
        if (bytes == null) {
            result = new JsonObject();
            if (model.namespace().equals("minecraft") && VANILLA_PARENTS.contains(path.substring(6))) {
                result.addProperty("parent", "minecraft:" + path);
            } else {
                result.addProperty("parent", "minecraft:block/cube_all");
                JsonObject textures = new JsonObject();
                textures.addProperty("all", block.namespace() + ":blocks/" + block.path());
                result.add("textures", textures);
                fallback = true;
            }
        } else {
            result = json(bytes);
            if (result.has("parent")) {
                Resource parent = resource(result.get("parent").getAsString(), "minecraft");
                if (!parent.namespace().equals("minecraft") || !parent.path().startsWith("block/")) {
                    throw new IOException("Unsupported custom block model parent");
                }
                result.addProperty("parent", "minecraft:" + parent.path());
            }
        }
        JsonObject textures = result.has("textures") ? result.getAsJsonObject("textures") : new JsonObject();
        for (JsonObject layer : List.of(defaults, variant)) {
            if (!layer.has("textures")) continue;
            var overlay = layer.getAsJsonObject("textures");
            overlay.entrySet().forEach(entry -> textures.add(entry.getKey(), entry.getValue()));
        }
        if (!textures.isEmpty()) result.add("textures", textures);
        JsonObject state = new JsonObject();
        state.addProperty("model", "minecraft:block/sponge");
        for (String property : List.of("x", "y", "uvlock")) {
            JsonElement value = variant.has(property) ? variant.get(property) : defaults.get(property);
            if (value != null) state.add(property, value);
        }
        return new Model(result, state, fallback);
    }

    private static Resource resource(String value, String defaultNamespace) throws IOException {
        var matcher = LOCATION.matcher(value);
        if (!matcher.matches() || ".".equals(matcher.group(1)) || "..".equals(matcher.group(1))
                || Arrays.stream(matcher.group(2).split("/")).anyMatch(part -> part.equals(".") || part.equals(".."))) {
            throw new IOException("Invalid legacy asset reference");
        }
        return new Resource(matcher.group(1) == null ? defaultNamespace : matcher.group(1), matcher.group(2));
    }

    private static JsonObject json(byte[] bytes) {return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();}

    private static byte[] utf8(String text) {return text.getBytes(StandardCharsets.UTF_8);}

    private static byte[] metadata(String archive) throws IOException {
        try (var baseline = LegacyBlockResourcePacks.class.getResourceAsStream("/luckyjump/KatzeGames-LuckyJump.zip")) {
            if (baseline == null) throw new IOException("Missing LuckyJump resource-pack template");
            try (var zip = new ZipInputStream(baseline)) {
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                    if (!entry.getName().equals("pack.mcmeta")) continue;
                    JsonObject metadata = json(zip.readAllBytes());
                    metadata.getAsJsonObject("pack").addProperty("description", "LuckyJump - " + archive);
                    return utf8(metadata.toString());
                }
            }
        }
        throw new IOException("Missing pack.mcmeta in LuckyJump resource-pack template");
    }

    private static byte[] zip(Map<String, byte[]> files) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                var entry = new ZipEntry(file.getKey());
                entry.setTimeLocal(LocalDateTime.of(2000, 1, 1, 0, 0));
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static void write(Path file, byte[] bytes) throws IOException {
        if (Files.exists(file) && Files.size(file) == bytes.length && Arrays.equals(Files.readAllBytes(file), bytes)) return;
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "resource-pack-", ".tmp");
        try {
            Files.write(temporary, bytes);
            try {Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);}
            catch (AtomicMoveNotSupportedException exception) {Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(temporary);}
    }

    private record Resource(String namespace, String path) {}

    private record Model(JsonObject data, JsonObject state, boolean fallback) {}
}
