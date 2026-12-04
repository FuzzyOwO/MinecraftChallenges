package gg.itzkatze.katze.luckyjump.loot;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpLootTest {

    @Test
    void menuCatalogIncludesAllExpectedDropOutcomes() {
        LuckyDrops registry = LuckyJumpLoot.create(new LuckyMobListener());
        Set<String> ids = registry.entries().stream().map(LuckyDrop::id).collect(Collectors.toSet());
        assertTrue(ids.containsAll(Set.of("iron_block", "gold_block", "emerald_block", "diamond_block", "crafting_table", "anvil",
                "enchanting_table", "ice_star", "poison_star", "fire_star", "blessed_potion", "smoke_grenade", "throwable_milk",
                "paralysis_potion", "scout_potion", "cat_soup", "cactus_helmet", "cactus_chestplate", "cactus_leggings", "cactus_boots",
                "golden_apple", "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots", "fire_aspect_book", "fire_flower",
                "tnt_bow", "health_potions", "damage_potions", "example_cobweb", "example_mob")));
    }

}
