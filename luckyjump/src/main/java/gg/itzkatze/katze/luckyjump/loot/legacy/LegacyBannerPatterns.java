package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.DyeColor;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

record LegacyBannerPatterns(List<Layer> layers) {
    static LegacyBannerPatterns parse(Map<String, String> data) {
        List<Layer> layers = new ArrayList<>();
        for (String row : LegacyItemMetadata.list(data.get("Patterns"))) {
            var fields = LegacyItemMetadata.compound(row.strip());
            String pattern = fields.get("Pattern");
            if (pattern == null) throw new IllegalArgumentException("Missing legacy banner pattern");
            List<String> choices = pattern.startsWith("#randList(") && pattern.endsWith(")")
                    ? LegacyLuckyBlockParser.split(pattern.substring(10, pattern.length() - 1), ',').stream().map(String::strip).toList()
                    : List.of(pattern);
            String color = fields.getOrDefault("Color", "0");
            LegacyNumbers.parse(color, 15);
            layers.add(new Layer(choices, color));
            if (layers.size() > 16) throw new IllegalArgumentException("Too many legacy banner patterns");
        }
        return new LegacyBannerPatterns(List.copyOf(layers));
    }

    @SuppressWarnings("deprecation")
    List<Pattern> roll(RandomGenerator random) {
        List<Pattern> patterns = new ArrayList<>();
        for (var layer : layers) {
            String id = layer.choices().get(random.nextInt(layer.choices().size()));
            if (id.equals("o")) continue;
            var pattern = PatternType.getByIdentifier(id);
            if (pattern == null) continue;
            int color = Math.clamp((int) LegacyNumbers.parse(layer.color(), 15).applyAsDouble(random), 0, 15);
            patterns.add(new Pattern(DyeColor.values()[15 - color], pattern));
        }
        return patterns;
    }

    record Layer(List<String> choices, String color) {}
}
