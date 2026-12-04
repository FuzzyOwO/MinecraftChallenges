package gg.itzkatze.katze.luckyjump.loot.legacy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.inventory.ItemStack;

import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LegacyText {
    private static final Pattern RANDOM_LIST = Pattern.compile("#randList\\(([^()]*)\\)");

    private LegacyText() {}

    static String resolve(String source, RandomGenerator random) {
        return RANDOM_LIST.matcher(source).replaceAll(match -> {
            try {
                var options = LegacyLuckyBlockParser.split(match.group(1), ',');
                if (options.size() > 64 || options.stream().anyMatch(String::isBlank)) return Matcher.quoteReplacement(match.group());
                return Matcher.quoteReplacement(LegacyLuckyBlockParser.unquote(options.get(random.nextInt(options.size())).strip()));
            } catch (IllegalArgumentException invalid) {
                return Matcher.quoteReplacement(match.group());
            }
        });
    }

    static Component component(String source, RandomGenerator random) {
        return LegacyComponentSerializer.legacySection().deserialize(resolve(source, random).replaceAll("(?i)\\$([0-9a-fk-or])", "§$1"));
    }

    static Component playerText(Component text, String player) {
        return text.replaceText(builder -> builder.matchLiteral("#pName").replacement(Component.text(player)));
    }

    public static void personalize(ItemStack item, String player) {
        if (!item.hasItemMeta()) return;
        var meta = item.getItemMeta();
        var name = meta.customName();
        var lore = meta.lore();
        var renderedName = name == null ? null : playerText(name, player);
        var renderedLore = lore == null ? null : lore.stream().map(line -> playerText(line, player)).toList();
        if (!java.util.Objects.equals(name, renderedName) || !java.util.Objects.equals(lore, renderedLore)) {
            if (name != null) meta.customName(renderedName);
            if (lore != null) meta.lore(renderedLore);
            item.setItemMeta(meta);
        }
    }
}
