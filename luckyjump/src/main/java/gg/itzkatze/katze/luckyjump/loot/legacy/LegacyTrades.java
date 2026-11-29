package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import org.bukkit.Material;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

record LegacyTrades(List<Trade> recipes) {
    static LegacyTrades compile(String source, BiFunction<String, String, Material> items) {
        var recipes = new ArrayList<Trade>();
        for (String raw : LegacyItemMetadata.list(LegacyItemMetadata.compound(source).get("Recipes"))) {
            var data = LegacyItemMetadata.compound(raw.strip());
            var first = LegacyEntityActions.mobItem(LegacyItemMetadata.compound(data.get("buy")), items);
            var second = LegacyEntityActions.mobItem(LegacyItemMetadata.compound(data.get("buyB")), items);
            var result = LegacyEntityActions.mobItem(LegacyItemMetadata.compound(data.get("sell")), items);
            if (first == null || result == null) throw new IllegalArgumentException("Missing legacy trade item");
            int maxUses = Math.clamp(Integer.parseInt(data.getOrDefault("maxUses", "7")), 1, 10_000);
            recipes.add(new Trade(first, second, result, maxUses));
            if (recipes.size() > 64) throw new IllegalArgumentException("Too many legacy villager trades");
        }
        return new LegacyTrades(List.copyOf(recipes));
    }

    void apply(Villager villager, LuckyDropContext context, BiFunction<String, String, ItemStack> items) {
        if (recipes.isEmpty()) return;
        var offers = new ArrayList<MerchantRecipe>();
        for (var trade : recipes) {
            var recipe = new MerchantRecipe(trade.result().create(items, context), trade.maxUses());
            recipe.addIngredient(trade.first().create(items, context));
            if (trade.second() != null) recipe.addIngredient(trade.second().create(items, context));
            offers.add(recipe);
        }
        villager.setRecipes(offers);
    }

    record Trade(LegacyEntityActions.MobItem first, LegacyEntityActions.MobItem second, LegacyEntityActions.MobItem result, int maxUses) {}
}
