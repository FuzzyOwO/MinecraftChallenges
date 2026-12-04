package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

record LegacyPotionPayload(List<Entry> effects, int minimum, int maximum) {
    private static final Map<String, String> NATIVE_EQUIVALENTS = Map.of(
            "potioncore:levitate", "minecraft:levitation", "potioncore:slowfall", "minecraft:slow_falling",
            "potioncore:vulnerable", "minecraft:weakness");

    static LegacyPotionPayload parse(String raw) {
        return switch (raw == null ? "" : raw) {
            case "" -> new LegacyPotionPayload(List.of(), 0, 0);
            case "#luckyPotionEffects" -> pool(7, 10, List.of("speed", "haste", "strength", "instant_health", "jump_boost", "regeneration",
                    "resistance", "fire_resistance", "water_breathing", "invisibility", "night_vision", "health_boost", "absorption", "saturation"));
            case "#unluckyPotionEffects" -> pool(4, 7, List.of("slowness", "mining_fatigue", "instant_damage", "nausea", "blindness",
                    "hunger", "weakness", "poison", "wither"));
            default -> {
                List<Entry> effects = new ArrayList<>();
                for (String entry : LegacyItemMetadata.list(raw)) {
                    var tags = LegacyItemMetadata.compound(entry.strip());
                    String id = tags.getOrDefault("Id", tags.getOrDefault("id", ""));
                    if (id.isBlank()) continue;
                    String duration = tags.getOrDefault("Duration", "1");
                    String amplifier = tags.getOrDefault("Amplifier", "0");
                    if (id.startsWith("#") && !id.startsWith("#randList(")) LegacyEnchantments.expression(id);
                    LegacyEnchantments.expression(duration);
                    LegacyEnchantments.expression(amplifier);
                    effects.add(new Entry(id, duration, amplifier));
                }
                yield new LegacyPotionPayload(List.copyOf(effects), effects.size(), effects.size());
            }
        };
    }

    private static LegacyPotionPayload pool(int min, int max, List<String> ids) {
        return new LegacyPotionPayload(ids.stream().map(id -> new Entry(id, "#rand(200,1800)", "#rand(0,2)")).toList(), min, max);
    }

    void apply(PotionMeta meta, RandomGenerator random) {
        if (effects.isEmpty()) return;
        var available = new ArrayList<>(effects);
        int count = minimum == maximum ? maximum : random.nextInt(minimum, maximum + 1);
        for (int index = 0; index < count; index++) {
            Entry effect = minimum == effects.size() ? effects.get(index) : available.remove(random.nextInt(available.size()));
            String id = effect.id();
            if (id.startsWith("#randList(") && id.endsWith(")")) {
                var choices = LegacyLuckyBlockParser.split(id.substring(10, id.length() - 1), ',');
                id = choices.get(random.nextInt(choices.size())).strip();
            } else if (id.startsWith("#")) {
                id = Integer.toString(LegacyEnchantments.expression(id).roll(random));
            }
            String key = NATIVE_EQUIVALENTS.getOrDefault(id, LegacyItemEffects.vanillaEffectId(id));
            if (key == null) continue;
            var type = Registry.MOB_EFFECT.get(NamespacedKey.fromString(key));
            if (type == null) continue;
            int duration = Math.clamp(LegacyEnchantments.expression(effect.duration()).roll(random), 1, 120000);
            int amplifier = Math.clamp(LegacyEnchantments.expression(effect.amplifier()).roll(random), 0, 255);
            meta.addCustomEffect(new PotionEffect(type, duration, amplifier), true);
        }
    }

    record Entry(String id, String duration, String amplifier) {}
}
