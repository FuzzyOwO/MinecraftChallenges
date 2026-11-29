package gg.itzkatze.katze.text;

import org.junit.jupiter.api.Test;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.minimessage.translation.MiniMessageTranslationStore;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpTranslationsTest {

    @Test
    void allCustomItemsAndTheirDescriptionsHaveBothLanguages() throws Exception {
        Map<String, String> english = load("en"), german = load("de");
        List<String> keys = List.of("helmet.name", "chestplate.name", "leggings.name", "boots.name", "tnt_bow.name", "tnt_bow.lore",
                "tnt_arrow.name", "ice_star.name", "ice_star.lore", "poison_star.name", "poison_star.lore", "fire_star.name", "fire_star.lore",
                "tnt_bow.needs_arrows", "blessed_potion.name", "blessed_potion.lore", "smoke_grenade.name", "smoke_grenade.lore",
                "throwable_milk.name", "throwable_milk.lore", "paralysis_potion.name", "paralysis_potion.intro",
                "paralysis_potion.slowness", "paralysis_potion.mining_fatigue", "paralysis_potion.duration", "attack_or_defense.name",
                "scout_potion.name", "scout_potion.night_vision", "scout_potion.saturation", "scout_potion.water_breathing",
                "cat_soup.name", "cat_soup.lore", "cactus_helmet.name", "cactus_chestplate.name", "cactus_leggings.name", "cactus_boots.name",
                "fire_flower.name");
        for (String suffix : keys) {
            String key = "katze.luckyjump.item." + suffix;
            assertTrue(english.containsKey(key), key + " missing in English");
            assertTrue(german.containsKey(key), key + " missing in German");
        }
    }

    @Test
    void customItemNamesAndDescriptionsRenderForEachLanguage() throws Exception {
        MiniMessageTranslationStore store = MiniMessageTranslationStore.create(Key.key("katzegames", "luckyjump-item-test"), TextStyle.miniMessage());
        store.registerAll(Locale.ENGLISH, load("en"));
        store.registerAll(Locale.GERMAN, load("de"));
        KatzeTranslator translator = new KatzeTranslator(store);
        assertEquals("Ice Star", render(translator, "ice_star.name", Locale.ENGLISH));
        assertEquals("Eisstern", render(translator, "ice_star.name", Locale.GERMAN));
        assertEquals("TNT Bow", render(translator, "tnt_bow.name", Locale.ENGLISH));
        assertEquals("TNT Bogen", render(translator, "tnt_bow.name", Locale.GERMAN));
        assertEquals("Poisons players on impact.", render(translator, "poison_star.lore", Locale.ENGLISH));
        assertEquals("Vergiftet Spieler bei Aufprall", render(translator, "poison_star.lore", Locale.GERMAN));
    }

    private String render(KatzeTranslator translator, String suffix, Locale locale) {
        TranslatableComponent component = Component.translatable("katze.luckyjump.item." + suffix);
        return PlainTextComponentSerializer.plainText().serialize(translator.translate(component, locale));
    }

    @Test
    void translationsPassTheStartupValidation() throws Exception {
        assertEquals(List.of(), TextCheck.problems(List.of(new Bundle("luckyjump", load("en"), load("de"))), List.of()));
    }

    private Map<String, String> load(String language) throws Exception {
        Properties properties = new Properties();
        try (InputStreamReader reader = new InputStreamReader(getClass().getResourceAsStream("/lang/luckyjump/" + language + ".properties"), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties.stringPropertyNames().stream().collect(Collectors.toMap(key -> key, properties::getProperty));
    }

}
