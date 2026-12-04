package gg.itzkatze.katze.luckyjump.loot.impl;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.function.Predicate;

public final class ParalysisPotion implements Listener {
    private static final NamespacedKey KEY = new NamespacedKey("katzegames", "luckyjump_paralysis_potion");
    private static final int DURATION_TICKS = 80;
    private final Predicate<World> owned;

    public ParalysisPotion(Predicate<World> owned) {this.owned = owned;}

    public static ItemStack item() {
        ItemStack potion = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        meta.setColor(Color.fromRGB(0xC9B5EB));
        meta.customName(Component.translatable("katze.luckyjump.item.paralysis_potion.name", NamedTextColor.RED, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                lore("intro", NamedTextColor.GRAY),
                lore("slowness", NamedTextColor.RED),
                lore("mining_fatigue", NamedTextColor.RED),
                lore("duration", NamedTextColor.GRAY)));
        meta.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, DURATION_TICKS, 1), false);
        meta.addCustomEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, DURATION_TICKS, 1), false);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.BOOLEAN, true);
        potion.setItemMeta(meta);
        potion.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        return potion;
    }

    private static Component lore(String suffix, NamedTextColor color) {
        return Component.translatable("katze.luckyjump.item.paralysis_potion." + suffix, color)
                .decoration(TextDecoration.ITALIC, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void splash(PotionSplashEvent event) {
        if (!owned.test(event.getEntity().getWorld())
                || !event.getEntity().getItem().getPersistentDataContainer().has(KEY, PersistentDataType.BOOLEAN)) return;
        for (LivingEntity target : event.getAffectedEntities()) {
            // Vanilla weakens potion durations with distance from the splash.
            event.setIntensity(target, target instanceof Player ? 1 : 0);
        }
    }
}
