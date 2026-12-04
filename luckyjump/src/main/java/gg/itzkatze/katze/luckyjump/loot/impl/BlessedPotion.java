package gg.itzkatze.katze.luckyjump.loot.impl;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

public final class BlessedPotion {
    private BlessedPotion() {}

    public static ItemStack create(RandomGenerator random) {
        ItemStack potion = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        meta.customName(Component.translatable("katze.luckyjump.item.blessed_potion.name", NamedTextColor.GREEN, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.translatable("katze.luckyjump.item.blessed_potion.lore", NamedTextColor.DARK_PURPLE)
                .decoration(TextDecoration.ITALIC, false)));
        meta.setColor(Color.fromRGB(0xC9B5EB));
        for (Blessing blessing : roll(random)) meta.addCustomEffect(blessing.effect(), false);
        potion.setItemMeta(meta);
        potion.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        return potion;
    }

    static List<Blessing> roll(RandomGenerator random) {
        List<Blessing> pool = new ArrayList<>(List.of(Blessing.values()));
        List<Blessing> result = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) result.add(pool.remove(random.nextInt(pool.size())));
        return result;
    }

    enum Blessing {
        SPEED(60), HASTE(60), JUMP_BOOST(60), FIRE_RESISTANCE(60),
        REGENERATION(30), RESISTANCE(30), STRENGTH(30), ABSORPTION(45);

        private final int seconds;

        Blessing(int seconds) {this.seconds = seconds;}

        PotionEffect effect() {
            PotionEffectType type = switch (this) {
                case SPEED -> PotionEffectType.SPEED;
                case HASTE -> PotionEffectType.HASTE;
                case JUMP_BOOST -> PotionEffectType.JUMP_BOOST;
                case FIRE_RESISTANCE -> PotionEffectType.FIRE_RESISTANCE;
                case REGENERATION -> PotionEffectType.REGENERATION;
                case RESISTANCE -> PotionEffectType.RESISTANCE;
                case STRENGTH -> PotionEffectType.STRENGTH;
                case ABSORPTION -> PotionEffectType.ABSORPTION;
            };
            return new PotionEffect(type, seconds * 20, 0);
        }
    }
}
