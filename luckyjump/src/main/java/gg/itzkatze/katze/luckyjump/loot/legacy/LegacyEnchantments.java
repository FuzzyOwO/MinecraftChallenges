package gg.itzkatze.katze.luckyjump.loot.legacy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

final class LegacyEnchantments {
    private static final List<Integer> ARMOR = List.of(0, 1, 3, 4, 7, 34);
    private static final Map<String, Pool> POOLS = Map.ofEntries(
            Map.entry("#luckySwordEnchantments", new Pool(4, 6, List.of(16, 17, 18, 19, 20, 21, 34))),
            Map.entry("#luckyAxeEnchantments", new Pool(4, 6, List.of(16, 17, 18, 32, 34, 35))),
            Map.entry("#luckyToolEnchantments", new Pool(2, 3, List.of(32, 34, 35))),
            Map.entry("#luckyHelmetEnchantments", new Pool(4, 6, List.of(0, 1, 3, 4, 5, 6, 34))),
            Map.entry("#luckyChestplateEnchantments", new Pool(4, 6, ARMOR)),
            Map.entry("#luckyLeggingsEnchantments", new Pool(4, 6, ARMOR)),
            Map.entry("#luckyBootsEnchantments", new Pool(4, 6, List.of(0, 1, 2, 3, 4, 7, 34))),
            Map.entry("#luckyBowEnchantments", new Pool(3, 5, List.of(34, 48, 49, 50, 51))),
            Map.entry("#luckyFishingRodEnchantments", new Pool(2, 3, List.of(34, 61, 62))),
            Map.entry("#randEnchantment", new Pool(1, 1, List.of(0, 1, 2, 3, 4, 7, 16, 17, 18, 19, 20, 21, 32, 33, 34, 35, 48, 49, 50, 51, 61, 62))));

    private LegacyEnchantments() {}

    static Pool pool(String name) {
        var pool = POOLS.get(name);
        if (pool == null) throw new IllegalArgumentException("Unsupported legacy enchantment macro " + name);
        return pool;
    }

    record Pool(int min, int max, List<Integer> ids) {
        List<Integer> roll(RandomGenerator random) {
            var available = new ArrayList<>(ids);
            int count = random.nextInt(min, max + 1);
            var result = new ArrayList<Integer>(count);
            for (int i = 0; i < count; i++) result.add(available.remove(random.nextInt(available.size())));
            return result;
        }
    }

    static NumberExpression expression(String raw) {return expression(raw, 0);}

    private static NumberExpression expression(String raw, int depth) {
        if (depth > 8) throw new IllegalArgumentException("Legacy random numbers exceed eight levels of nesting");
        String value = raw.strip().replace("'#'", "#").replaceFirst("(?<=\\d)[bBsSiIlL]$", "");
        if (value.startsWith("#randList(") && value.endsWith(")")) {
            var options = LegacyLuckyBlockParser.split(value.substring(10, value.length() - 1), ',').stream()
                    .map(option -> expression(option, depth + 1)).toList();
            return random -> options.get(random.nextInt(options.size())).roll(random);
        }
        return LegacyEntityActions.IntRange.parse(value, -16_777_215, 16_777_215)::roll;
    }

    @FunctionalInterface
    interface NumberExpression {int roll(RandomGenerator random);}
}
