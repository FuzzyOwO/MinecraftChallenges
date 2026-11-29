package gg.itzkatze.katze.luckyjump.loot.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

record LegacyArmor(Piece piece, Material carrier, String texture, Profile profile, NamespacedKey model) {
    private static final byte[] PNG_SIGNATURE = HexFormat.of().parseHex("89504e470d0a1a0a");
    private static final Map<String, String> VANILLA = Map.of(
            "leather", "LEATHER", "chainmail", "CHAINMAIL", "iron", "IRON", "iron_ingot", "IRON",
            "gold", "GOLDEN", "gold_ingot", "GOLDEN", "diamond", "DIAMOND");

    enum Piece {
        HELMET("helmets", 11, EquipmentSlotGroup.HEAD),
        CHESTPLATE("chestplates", 16, EquipmentSlotGroup.CHEST),
        LEGGINGS("leggings", 15, EquipmentSlotGroup.LEGS),
        BOOTS("boots", 13, EquipmentSlotGroup.FEET);

        final String file;
        final int durabilityMultiplier;
        final EquipmentSlotGroup slot;

        Piece(String file, int durabilityMultiplier, EquipmentSlotGroup slot) {
            this.file = file;
            this.durabilityMultiplier = durabilityMultiplier;
            this.slot = slot;
        }
    }

    static Piece piece(String file) {
        for (Piece piece : Piece.values()) if (file.equals("config/item_additions/" + piece.file + ".txt")) return piece;
        return null;
    }

    static LegacyArmor parse(Piece piece, String[] fields, Map<String, Profile> profiles, NamespacedKey model) {
        String sourceMaterial = fields.length > 2 ? fields[2].strip() : "";
        String texture = fields.length > 3 ? fields[3].strip() : "";
        String vanilla = VANILLA.getOrDefault(sourceMaterial.replaceFirst("^minecraft:", ""), "DIAMOND");
        Material carrier = Material.valueOf(vanilla + "_" + piece.name());
        return new LegacyArmor(piece, carrier, texture.toLowerCase(java.util.Locale.ROOT),
                profiles.get(LegacyItemEffects.normalizeId(sourceMaterial)), model);
    }

    static Map<String, Profile> profiles(byte[] bytes) throws IOException {
        Map<String, Profile> profiles = new HashMap<>();
        if (bytes == null) return profiles;
        for (String line : LegacyLuckyBlockParser.decodeLines(bytes)) {
            String[] fields = line.strip().split("_____", -1);
            if (fields.length < 9) continue;
            String[] protection = fields[8].split("-");
            if (protection.length != Piece.values().length) continue;
            try {
                int enchantability = Integer.parseInt(fields[6].strip());
                int durability = Integer.parseInt(fields[7].strip());
                int[] defense = Arrays.stream(protection).map(String::strip).mapToInt(Integer::parseInt).toArray();
                if (enchantability < 0 || durability <= 0 || durability > Integer.MAX_VALUE / 16
                        || Arrays.stream(defense).anyMatch(value -> value < 0)) continue;
                profiles.putIfAbsent(LegacyItemEffects.normalizeId(fields[0]), new Profile(enchantability, durability, defense));
            } catch (NumberFormatException ignored) {
                // A malformed material can still use a vanilla carrier.
            }
        }
        return profiles;
    }

    void applyStats(ItemMeta meta) {
        if (profile == null) return;
        if (meta instanceof Damageable damageable) damageable.setMaxDamage(profile.durabilityFactor() * piece.durabilityMultiplier);
        if (profile.enchantability() > 0) meta.setEnchantable(profile.enchantability());
        meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(new NamespacedKey("katzegames", "legacy/armor/" + piece.file),
                profile.defense()[piece.ordinal()], AttributeModifier.Operation.ADD_NUMBER, piece.slot));
    }

    void applyComponents(ItemStack item) {
        if (profile != null && profile.enchantability() == 0) item.unsetData(DataComponentTypes.ENCHANTABLE);
        if (model == null) return;
        var equippable = item.getData(DataComponentTypes.EQUIPPABLE);
        if (equippable != null) item.setData(DataComponentTypes.EQUIPPABLE, equippable.toBuilder().assetId(model));
    }

    static Set<String> export(LegacyPackSource.Table source, LegacyCustomItems items, Map<String, byte[]> output) throws IOException {
        Set<String> exported = new HashSet<>();
        long size = 0;
        for (String id : items.paths().stream().sorted().toList()) {
            LegacyArmor armor = items.get("lootplusplus:" + id).armor();
            if (armor == null) continue;
            String location = armor.texture().replaceFirst("_layer:([12])$", "_layer_$1");
            if (!location.contains(":")) location = "lootplusplus:" + location;
            if (!location.matches("[a-z0-9_.-]+:[a-z0-9_-][a-z0-9_.-]*(/[a-z0-9_-][a-z0-9_.-]*)*")) continue;
            String[] parts = location.split(":", 2);
            String layer = armor.piece() == Piece.LEGGINGS ? "humanoid_leggings" : "humanoid";
            String path = "legacy/" + parts[0] + "/" + parts[1];
            String destination = "assets/katzegames/textures/entity/equipment/" + layer + "/" + path + ".png";
            if (!output.containsKey(destination)) {
                String legacy = "assets/" + parts[0] + "/textures/models/armor/" + parts[1];
                byte[] bytes = source.asset(legacy + ".png");
                if (bytes == null) bytes = source.asset(legacy + " .png");
                if (bytes == null || !Arrays.equals(Arrays.copyOf(bytes, PNG_SIGNATURE.length), PNG_SIGNATURE)) continue;
                size += bytes.length;
                if (size > 48 * 1024 * 1024L) throw new IOException("Custom armor textures exceed 48 MiB");
                output.put(destination, bytes);
            }
            JsonObject texture = new JsonObject();
            texture.addProperty("texture", "katzegames:" + path);
            JsonArray textures = new JsonArray();
            textures.add(texture);
            JsonObject layers = new JsonObject();
            layers.add(layer, textures);
            JsonObject equipment = new JsonObject();
            equipment.add("layers", layers);
            output.put("assets/katzegames/equipment/legacy/" + id + ".json", equipment.toString().getBytes(StandardCharsets.UTF_8));
            exported.add(id);
        }
        return Set.copyOf(exported);
    }

    record Profile(int enchantability, int durabilityFactor, int[] defense) {}
}
