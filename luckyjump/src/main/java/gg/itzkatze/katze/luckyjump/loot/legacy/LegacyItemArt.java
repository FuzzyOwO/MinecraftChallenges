package gg.itzkatze.katze.luckyjump.loot.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.Material;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class LegacyItemArt {
    private static final byte[] PNG_SIGNATURE = HexFormat.of().parseHex("89504e470d0a1a0a");

    private LegacyItemArt() {}

    static Set<String> append(LegacyPackSource.Table source, LegacyCustomItems definitions, Map<String, byte[]> output,
                              Set<String> transparentBlocks) throws IOException {
        Set<String> exported = new HashSet<>();
        long size = 0;
        for (String id : definitions.paths().stream().sorted().toList()) {
            var definition = definitions.get("lootplusplus:" + id);
            boolean bow = definition.material() == Material.BOW;
            boolean block = definition.placeable();
            String parent = modelParent(definition.material(), block);
            Sprite sprite = read(source, id, block ? "block" : "item");
            if (!block) {
                Sprite referenced = readModelSprite(source, id);
                if (referenced != null) sprite = referenced;
            }
            if (sprite == null && bow) sprite = read(source, id + "_standby");
            if (sprite == null) continue;
            if (block && hasTransparency(sprite.bytes())) transparentBlocks.add(id);
            size += exportSprite(source, output, id, sprite, parent, block);
            JsonObject itemModel = reference(id);
            if (bow) {
                JsonArray entries = new JsonArray();
                int[] thresholds = {0, 13, 18};
                for (int i = 0; i < thresholds.length; i++) {
                    String frameId = id + "_pulling_" + i;
                    Sprite frame = read(source, frameId);
                    Sprite referenced = readModelSprite(source, frameId);
                    if (referenced != null) frame = referenced;
                    if (frame == null) continue;
                    size += exportSprite(source, output, frameId, frame, parent, false);
                    JsonObject entry = new JsonObject();
                    entry.addProperty("threshold", thresholds[i]);
                    entry.add("model", reference(frameId));
                    entries.add(entry);
                }
                if (!entries.isEmpty()) {
                    JsonObject drawing = new JsonObject();
                    drawing.addProperty("type", "minecraft:range_dispatch");
                    drawing.addProperty("property", "minecraft:use_duration");
                    drawing.add("entries", entries);
                    drawing.add("fallback", itemModel);
                    JsonObject active = new JsonObject();
                    active.addProperty("type", "minecraft:condition");
                    active.addProperty("property", "minecraft:using_item");
                    active.add("on_true", drawing);
                    active.add("on_false", itemModel);
                    itemModel = active;
                }
            }
            if (size > 48 * 1024 * 1024L) throw new IOException("Custom item textures exceed 48 MiB");

            JsonObject item = new JsonObject();
            item.add("model", itemModel);
            output.put("assets/katzegames/items/legacy/" + id + ".json", utf8(item));
            exported.add(id);
        }
        if (!transparentBlocks.isEmpty()) {
            String carrier = BlockMutationTracker.TRANSPARENT_CARRIER.name().toLowerCase(Locale.ROOT);
            output.put("assets/minecraft/blockstates/" + carrier + ".json", """
                    {"variants":{"waterlogged=false":{"model":"katzegames:block/legacy_empty"},"waterlogged=true":{"model":"minecraft:block/oxidized_copper_grate"}}}
                    """.getBytes(StandardCharsets.UTF_8));
            output.put("assets/katzegames/models/block/legacy_empty.json", """
                    {"textures":{"particle":"minecraft:block/oxidized_copper_grate"},"elements":[]}
                    """.getBytes(StandardCharsets.UTF_8));
        }
        return Set.copyOf(exported);
    }

    private static boolean hasTransparency(byte[] png) {
        if (png.length < 33) return false;
        var header = ByteBuffer.wrap(png);
        int width = header.getInt(16);
        int height = header.getInt(20);
        if (width <= 0 || height <= 0 || (long) width * height > 4_194_304) return false;
        try {
            var image = ImageIO.read(new ByteArrayInputStream(png));
            if (image == null || !image.getColorModel().hasAlpha()) return false;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) if ((image.getRGB(x, y) >>> 24) < 255) return true;
            }
        } catch (IOException ignored) {
            // Defer malformed textures to the client as with the other legacy item art.
        }
        return false;
    }

    private static Sprite read(LegacyPackSource.Table source, String id) throws IOException {
        return read(source, id, "item");
    }

    private static Sprite readModelSprite(LegacyPackSource.Table source, String id) throws IOException {
        byte[] model = source.asset("assets/lootplusplus/models/item/" + id + ".json");
        if (model == null) return null;
        try {
            var parsed = JsonParser.parseString(new String(model, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return null;
            var textures = parsed.getAsJsonObject().get("textures");
            if (textures == null || !textures.isJsonObject()) return null;
            var layer = textures.getAsJsonObject().get("layer0");
            if (layer == null || !layer.isJsonPrimitive() || !layer.getAsJsonPrimitive().isString()) return null;
            String location = layer.getAsString();
            if (!location.contains(":")) location = "lootplusplus:" + location;
            if (!location.matches("[a-zA-Z0-9_][a-zA-Z0-9_.-]*:[a-zA-Z0-9_][a-zA-Z0-9_.-]*(?:/[a-zA-Z0-9_][a-zA-Z0-9_.-]*)*")) return null;
            String[] parts = location.split(":", 2);
            String path = "assets/" + parts[0] + "/textures/" + (parts[1].contains("/") ? parts[1] : "items/" + parts[1]);
            Sprite sprite = readSprite(source, path + ".png");
            if (sprite != null) return sprite;
            return readSprite(source, path.replaceFirst("/textures/items?/", parts[1].startsWith("items/") ? "/textures/item/" : "/textures/items/") + ".png");
        } catch (com.google.gson.JsonParseException exception) {
            return null;
        }
    }

    private static Sprite read(LegacyPackSource.Table source, String id, String type) throws IOException {
        String path = "assets/lootplusplus/textures/" + type + "s/" + id + ".png";
        byte[] bytes = source.asset(path);
        if (bytes == null) {
            path = "assets/lootplusplus/textures/" + type + "/" + id + ".png";
            bytes = source.asset(path);
        }
        return sprite(path, bytes);
    }

    private static Sprite readSprite(LegacyPackSource.Table source, String path) throws IOException {return sprite(path, source.asset(path));}

    private static Sprite sprite(String path, byte[] bytes) {
        return bytes == null || !Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE) ? null : new Sprite(path, bytes);
    }

    private static long exportSprite(LegacyPackSource.Table source, Map<String, byte[]> output, String id, Sprite sprite,
                                     String parent, boolean block) throws IOException {
        String outputTexture = "assets/katzegames/textures/item/legacy/" + id + ".png";
        output.put(outputTexture, sprite.bytes());
        byte[] animation = source.asset(sprite.path() + ".mcmeta");
        if (animation != null) output.put(outputTexture + ".mcmeta", animation);
        JsonObject model = new JsonObject();
        model.addProperty("parent", parent);
        JsonObject textures = new JsonObject();
        textures.addProperty(block ? "all" : "layer0", "katzegames:item/legacy/" + id);
        model.add("textures", textures);
        output.put("assets/katzegames/models/item/legacy/" + id + ".json", utf8(model));
        return sprite.bytes().length + (animation == null ? 0L : animation.length);
    }

    private static JsonObject reference(String id) {
        JsonObject model = new JsonObject();
        model.addProperty("type", "minecraft:model");
        model.addProperty("model", "katzegames:item/legacy/" + id);
        return model;
    }

    private static String modelParent(Material material, boolean block) {
        if (block) return "minecraft:block/cube_all";
        return switch (material) {
            case BOW -> "minecraft:item/bow";
            case NETHERITE_AXE, NETHERITE_SWORD, NETHERITE_PICKAXE, NETHERITE_HOE, NETHERITE_SHOVEL -> "minecraft:item/handheld";
            default -> "minecraft:item/generated";
        };
    }

    private static byte[] utf8(JsonObject json) {return json.toString().getBytes(StandardCharsets.UTF_8);}

    private record Sprite(String path, byte[] bytes) {}
}
