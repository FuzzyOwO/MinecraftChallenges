package gg.itzkatze.katze.luckyjump.loot.legacy;

import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

final class LegacyNumbers {
    private LegacyNumbers() {}

    static ToDoubleFunction<RandomGenerator> parse(String raw, double limit) {return parse(raw, limit, 0);}

    private static ToDoubleFunction<RandomGenerator> parse(String raw, double limit, int depth) {
        if (depth > 8) throw new IllegalArgumentException("Legacy number nesting exceeds eight levels");
        String token = raw.strip().replace("'#'", "#").replaceFirst("(?<=[)0-9])[bBsSfFdDiIlL]$", "");
        if (token.startsWith("#randList(") && token.endsWith(")")) {
            var options = LegacyLuckyBlockParser.split(token.substring(10, token.length() - 1), ',').stream()
                    .map(option -> parse(option, limit, depth + 1)).toList();
            return random -> options.get(random.nextInt(options.size())).applyAsDouble(random);
        }
        if (token.startsWith("#rand(") && token.endsWith(")")) {
            var range = LegacyLuckyBlockParser.split(token.substring(6, token.length() - 1), ',');
            if (range.size() != 2) throw new IllegalArgumentException("Invalid legacy random range");
            double from = LegacyEventActions.decimal(range.getFirst(), -limit, limit);
            double to = LegacyEventActions.decimal(range.getLast(), from, limit);
            if (from == to) return random -> from;
            if (from == Math.rint(from) && to == Math.rint(to) && from >= Integer.MIN_VALUE && to < Integer.MAX_VALUE) {
                return random -> random.nextInt((int) from, (int) to + 1);
            }
            return random -> random.nextDouble(from, to);
        }
        double value = LegacyEventActions.decimal(token, -limit, limit);
        return random -> value;
    }
}
