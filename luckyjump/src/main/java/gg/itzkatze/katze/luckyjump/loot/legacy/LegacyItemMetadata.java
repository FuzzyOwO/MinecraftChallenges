package gg.itzkatze.katze.luckyjump.loot.legacy;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

record LegacyItemMetadata(String name, List<String> lore, boolean unbreakable, List<Enchant> enchants, List<Stat> stats,
                          List<RandomEnchant> randomEnchants, List<LegacyEnchantments.Pool> enchantPools, LegacyPotionPayload potion,
                          List<RandomStat> randomStats, String leatherColor, LegacyBannerPatterns banner, String chestType) {

    private static final Map<Integer, String> ENCHANTMENTS = Map.ofEntries(
            Map.entry(0, "protection"), Map.entry(1, "fire_protection"), Map.entry(2, "feather_falling"),
            Map.entry(3, "blast_protection"), Map.entry(4, "projectile_protection"), Map.entry(5, "respiration"),
            Map.entry(6, "aqua_affinity"), Map.entry(7, "thorns"), Map.entry(16, "sharpness"),
            Map.entry(17, "smite"), Map.entry(18, "bane_of_arthropods"), Map.entry(19, "knockback"),
            Map.entry(20, "fire_aspect"), Map.entry(21, "looting"), Map.entry(32, "efficiency"),
            Map.entry(33, "silk_touch"), Map.entry(34, "unbreaking"), Map.entry(35, "fortune"),
            Map.entry(48, "power"), Map.entry(49, "punch"), Map.entry(50, "flame"), Map.entry(51, "infinity"),
            Map.entry(61, "luck_of_the_sea"), Map.entry(62, "lure"), Map.entry(8, "depth_strider")
    );
    private static final Map<String, String> ATTRIBUTES = Map.of(
            "generic.attackDamage", "attack_damage", "generic.maxHealth", "max_health",
            "generic.movementSpeed", "movement_speed", "generic.knockbackResistance", "knockback_resistance"
    );

    static LegacyItemMetadata parse(String source) {
        Map<String, String> tags = compound(source);
        if (tags.containsKey("NBTTag")) {
            var merged = new LinkedHashMap<>(compound(tags.get("NBTTag")));
            merged.putAll(tags);
            tags = merged;
        }
        Map<String, String> display = compound(tags.get("display"));
        List<Enchant> enchants = new ArrayList<>();
        List<RandomEnchant> randomEnchants = new ArrayList<>();
        List<LegacyEnchantments.Pool> pools = new ArrayList<>();
        String enchantments = tags.getOrDefault("StoredEnchantments", tags.get("ench"));
        List<String> entries = enchantments != null && enchantments.startsWith("#") ? List.of(enchantments) : list(enchantments);
        for (String entry : entries) {
            String value = entry.strip();
            if (value.startsWith("#")) {
                pools.add(LegacyEnchantments.pool(value));
                continue;
            }
            Map<String, String> fields = compound(value);
            String rawId = fields.getOrDefault("id", "-1");
            String rawLevel = fields.getOrDefault("lvl", "0");
            if (rawId.startsWith("#") || rawLevel.startsWith("#")) {
                LegacyEnchantments.expression(rawId);
                LegacyEnchantments.expression(rawLevel);
                randomEnchants.add(new RandomEnchant(rawId, rawLevel));
                continue;
            }
            String key = enchantId(rawId);
            int level = Integer.parseInt(rawLevel.replaceFirst("[sSbB]$", ""));
            if (key != null && level > 0) enchants.add(new Enchant(key, Math.min(level, 255)));
        }
        List<Stat> stats = new ArrayList<>();
        List<RandomStat> randomStats = new ArrayList<>();
        for (String entry : list(tags.get("AttributeModifiers"))) {
            Map<String, String> fields = compound(entry);
            String key = ATTRIBUTES.get(fields.getOrDefault("AttributeName", ""));
            if (key == null) continue;
            int operation = Integer.parseInt(fields.getOrDefault("Operation", "0"));
            String raw = fields.getOrDefault("Amount", "0");
            if (raw.startsWith("#")) {
                LegacyNumbers.parse(raw, 1_000_000);
                if (operation >= 0 && operation <= 2) randomStats.add(new RandomStat(key, raw, operation));
                continue;
            }
            double amount = Double.parseDouble(raw.replaceFirst("[dDfF]$", ""));
            if (Double.isFinite(amount) && operation >= 0 && operation <= 2) stats.add(new Stat(key, amount, operation));
        }
        String unbreakable = tags.getOrDefault("Unbreakable", "false");
        String color = display.get("color");
        if (color != null) LegacyNumbers.parse(color, 0xFFFFFF);
        return new LegacyItemMetadata(display.get("Name"), list(display.get("Lore")).stream()
                .map(String::strip).map(LegacyLuckyBlockParser::unquote).toList(),
                unbreakable.equalsIgnoreCase("true") || unbreakable.equalsIgnoreCase("1b") || unbreakable.equals("1"),
                List.copyOf(enchants), List.copyOf(stats), List.copyOf(randomEnchants), List.copyOf(pools),
                LegacyPotionPayload.parse(tags.get("CustomPotionEffects")), List.copyOf(randomStats), color,
                LegacyBannerPatterns.parse(compound(tags.get("BlockEntityTag"))), tags.get("Type"));
    }

    private static String enchantId(String id) {
        if (id.matches("-?\\d+[bBsS]?")) return ENCHANTMENTS.get(Integer.parseInt(id.replaceFirst("[bBsS]$", "")));
        if (id.matches("minecraft:[a-z0-9_]+")) return id.substring("minecraft:".length());
        throw new IllegalArgumentException("Unsupported legacy enchantment " + id);
    }

    static Map<String, String> compound(String raw) {
        if (raw == null || raw.equals("()")) return Map.of();
        if (raw.startsWith("{") && raw.endsWith("}")) {
            String body = raw.substring(1, raw.length() - 1);
            if (body.isBlank()) return Map.of();
            Map<String, String> fields = new LinkedHashMap<>();
            for (String entry : LegacyLuckyBlockParser.split(body, ',')) {
                var parts = LegacyLuckyBlockParser.split(entry, ':');
                if (parts.size() < 2) throw new IllegalArgumentException("Invalid recipe NBT field");
                String key = LegacyLuckyBlockParser.unquote(parts.getFirst().strip());
                String value = LegacyLuckyBlockParser.unquote(String.join(":", parts.subList(1, parts.size())).strip());
                if (fields.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Duplicate recipe NBT field: " + key);
            }
            return fields;
        }
        if (!raw.startsWith("(") || !raw.endsWith(")")) throw new IllegalArgumentException("Invalid legacy compound");
        return LegacyLuckyBlockParser.fields(LegacyLuckyBlockParser.split(raw.substring(1, raw.length() - 1), ','));
    }

    static List<String> list(String raw) {
        if (raw == null || raw.equals("[]")) return List.of();
        if (!raw.startsWith("[") || !raw.endsWith("]")) throw new IllegalArgumentException("Invalid legacy list");
        return LegacyLuckyBlockParser.split(raw.substring(1, raw.length() - 1), ',');
    }

    void apply(ItemMeta meta, Material material, String fallbackName, EquipmentSlotGroup slots) {
        apply(meta, material, fallbackName, slots, RandomGenerator.getDefault());
    }

    void apply(ItemMeta meta, Material material, String fallbackName, EquipmentSlotGroup slots, RandomGenerator random) {
        if (name != null) meta.customName(LegacyText.component(name, random));
        else if (fallbackName != null) meta.customName(LegacyText.component(fallbackName, random));
        if (!lore.isEmpty()) meta.lore(lore.stream().map(line -> LegacyText.component(line, random)).toList());
        if (unbreakable) meta.setUnbreakable(true);
        LegacyLootChest.configure(meta, chestType);
        if (meta instanceof org.bukkit.inventory.meta.PotionMeta potions) potion.apply(potions, random);
        if (!banner.layers().isEmpty() && meta instanceof org.bukkit.inventory.meta.BannerMeta flags) flags.setPatterns(banner.roll(random));
        if (leatherColor != null && meta instanceof org.bukkit.inventory.meta.LeatherArmorMeta leather) {
            int color = Math.clamp((int) LegacyNumbers.parse(leatherColor, 0xFFFFFF).applyAsDouble(random), 0, 0xFFFFFF);
            leather.setColor(org.bukkit.Color.fromRGB(color));
        }
        for (Enchant enchant : enchants) addEnchant(meta, enchant.key(), enchant.level(), random);
        for (RandomEnchant enchant : randomEnchants) {
            var key = ENCHANTMENTS.get(LegacyEnchantments.expression(enchant.id()).roll(random));
            int level = LegacyEnchantments.expression(enchant.level()).roll(random);
            if (key != null && level > 0) addEnchant(meta, key, Math.min(level, 255), random);
        }
        for (var pool : enchantPools) {
            for (int id : pool.roll(random)) addEnchant(meta, ENCHANTMENTS.get(id), 0, random);
        }
        if ((!stats.isEmpty() || !randomStats.isEmpty()) && !meta.hasAttributeModifiers()) meta.setAttributeModifiers(material.getDefaultAttributeModifiers());
        var rolled = new ArrayList<>(stats);
        for (var stat : randomStats) rolled.add(new Stat(stat.key(), LegacyNumbers.parse(stat.expression(), 1_000_000).applyAsDouble(random), stat.operation()));
        for (int index = 0; index < rolled.size(); index++) {
            Stat stat = rolled.get(index);
            var attribute = RegistryAccess.registryAccess().getRegistry(RegistryKey.ATTRIBUTE).get(NamespacedKey.minecraft(stat.key()));
            if (attribute != null) meta.addAttributeModifier(attribute, new AttributeModifier(
                    new NamespacedKey("katzegames", "legacy/" + stat.key() + "/" + index), stat.amount(),
                    switch (stat.operation()) {
                        case 0 -> AttributeModifier.Operation.ADD_NUMBER;
                        case 1 -> AttributeModifier.Operation.ADD_SCALAR;
                        case 2 -> AttributeModifier.Operation.MULTIPLY_SCALAR_1;
                        default -> throw new IllegalStateException("Unrecognized legacy attribute operation");
                    }, slots));
        }
    }

    private static void addEnchant(ItemMeta meta, String key, int level, RandomGenerator random) {
        var value = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft(key));
        if (value == null) return;
        int amount = level == 0 ? random.nextInt(1, value.getMaxLevel() + 1) : level;
        if (meta instanceof EnchantmentStorageMeta book) book.addStoredEnchant(value, amount, true);
        else meta.addEnchant(value, amount, true);
    }

    record Enchant(String key, int level) {}
    record RandomEnchant(String id, String level) {}
    record RandomStat(String key, String expression, int operation) {}
    record Stat(String key, double amount, int operation) {}
}
