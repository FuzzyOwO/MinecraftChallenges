package gg.itzkatze.katze.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ItemTranslations {
    private static final NamespacedKey LANGUAGE = key("language");
    private static final NamespacedKey NAME = key("name");
    private static final NamespacedKey ITEM_NAME = key("item_name");
    private static final NamespacedKey LORE = key("lore");
    private static final GsonComponentSerializer SERIALIZER = GsonComponentSerializer.gson();

    private ItemTranslations() {}

    private static NamespacedKey key(String field) {return new NamespacedKey("katzegames", "item_translation_" + field);}

    public static ItemStack localize(ItemStack item, Player player) {
        return localize(item, player.locale());
    }

    static ItemStack localize(ItemStack item, Locale locale) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return item;
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        Locale target = KatzeTranslator.normalize(locale);
        String previousLanguage = data.get(LANGUAGE, PersistentDataType.STRING);
        if (target.getLanguage().equals(previousLanguage)) return item;
        Locale previous = previousLanguage == null ? null : Locale.forLanguageTag(previousLanguage);

        List<Component> name = translate(single(meta.customName()), data, NAME, previous, target, false);
        List<Component> itemName = translate(single(meta.hasItemName() ? meta.itemName() : null), data, ITEM_NAME, previous, target, false);
        List<Component> lore = translate(meta.lore() == null ? List.of() : meta.lore(), data, LORE, previous, target, true);
        if (name == null && itemName == null && lore == null && previous == null) return item;
        if (name != null) meta.customName(name.getFirst());
        if (itemName != null) meta.itemName(itemName.getFirst());
        if (lore != null) meta.lore(lore);
        data.set(LANGUAGE, PersistentDataType.STRING, target.getLanguage());
        ItemStack translated = item.clone();
        translated.setItemMeta(meta);
        return translated;
    }

    private static List<Component> single(Component component) {
        return component == null ? List.of() : List.of(component);
    }

    private static List<Component> translate(List<Component> current, PersistentDataContainer data, NamespacedKey key,
                                              Locale previous, Locale target, boolean splitLines) {
        List<Component> source = current;
        if (current.stream().anyMatch(Texts::holdsOwnKey)) {
            data.set(key, PersistentDataType.LIST.strings(), current.stream().map(SERIALIZER::serialize).toList());
        } else {
            List<String> saved = data.get(key, PersistentDataType.LIST.strings());
            if (saved == null || previous == null) return null;
            try {
                source = saved.stream().map(SERIALIZER::deserialize).toList();
            } catch (IllegalArgumentException exception) {
                data.remove(key);
                return null;
            }
            if (source.isEmpty() || !current.stream().map(Component::compact).toList()
                    .equals(render(source, previous, splitLines).stream().map(Component::compact).toList())) {
                data.remove(key);
                return null;
            }
        }
        return render(source, target, splitLines);
    }

    private static List<Component> render(List<Component> source, Locale locale, boolean splitLines) {
        List<Component> rendered = new ArrayList<>();
        for (Component line : source) {
            Component text = GlobalTranslator.render(line, locale);
            if (splitLines) rendered.addAll(Texts.lines(text));
            else rendered.add(text);
        }
        return rendered;
    }
}
