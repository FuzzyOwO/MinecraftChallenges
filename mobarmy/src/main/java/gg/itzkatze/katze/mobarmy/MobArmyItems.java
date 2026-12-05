package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.gui.GUIClickableItem;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.TextArg;
import gg.itzkatze.katze.util.ItemStackCreator;
import gg.itzkatze.katze.util.KatzeColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

final class MobArmyItems {

    private MobArmyItems() {}

    static ItemStack item(Material material, Component title, List<Component> lore) {
        return ItemStackCreator.getStack(styled(title), material, 1, lore.stream().map(MobArmyItems::styled).toList());
    }

    static Component styled(Component text) {
        return text.colorIfAbsent(KatzeColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    static GUIClickableItem button(int slot, ItemStack item, BiConsumer<InventoryClickEvent, KatzePlayer> action) {
        return new GUIClickableItem(slot) {
            @Override
            public void run(InventoryClickEvent event, KatzePlayer player) {action.accept(event, player);}

            @Override
            public ItemStack getItem(KatzePlayer player) {return item;}
        };
    }

    static Component name(MobArmyMatch.CapturedMob mob) {
        return Component.translatable("entity.minecraft." + mob.type.toLowerCase(Locale.ROOT));
    }

    static ItemStack mobItem(List<MobArmyMatch.CapturedMob> mobs, int wave, boolean details) {
        var mob = mobs.getFirst();
        Material material = Material.matchMaterial(mob.type + "_SPAWN_EGG");
        if (material == null) material = Material.PAPER;
        return item(material, name(mob), mobLore(mobs, wave, details));
    }

    static List<Component> mobLore(List<MobArmyMatch.CapturedMob> mobs, int wave, boolean details) {
        List<Component> lore = new ArrayList<>();
        if (details) lore.add(Component.translatable("katze.mobarmy.collected", TextArg.number("count", mobs.size())));
        else {
            lore.add(Component.translatable("katze.mobarmy.gui.assigned", TextArg.number("count", mobs.stream().filter(entry -> entry.wave == wave).count())));
            lore.add(Component.translatable("katze.mobarmy.gui.available", TextArg.number("count", mobs.stream().filter(entry -> entry.wave == -1).count())));
            lore.add(Component.empty());
            lore.add(Component.translatable("katze.mobarmy.gui.add").color(KatzeColor.LIGHT_GRAY));
            lore.add(Component.translatable("katze.mobarmy.gui.remove").color(KatzeColor.LIGHT_GRAY));
        }
        return lore.stream().map(MobArmyItems::styled).toList();
    }

    static Material limitIcon(EntityType type) {
        Material material = Material.matchMaterial(type.name() + "_SPAWN_EGG");
        return material == null ? Material.PAPER : material;
    }

    static ItemStack limitItem(EntityType type, int cap, int count) {
        return item(limitIcon(type), Component.translatable("entity.minecraft." + type.name().toLowerCase(Locale.ROOT)), limitLore(cap, count));
    }

    static List<Component> limitLore(int cap, int count) {
        if (cap == 0) return List.of(styled(Component.translatable("katze.mobarmy.gui.disabled")));
        if (cap == MobLimitTable.UNLIMITED) return List.of(styled(Component.translatable("katze.mobarmy.gui.uncapped")));
        if (count < 0) return List.of(styled(Component.translatable("katze.mobarmy.gui.cap_total", TextArg.number("cap", cap))));
        return List.of(styled(Component.translatable("katze.mobarmy.gui.cap",
                TextArg.number("count", count), TextArg.number("cap", cap))));
    }

    static List<Component> waveLore(MobArmyMatch.Side side, int wave) {
        List<Component> lore = new ArrayList<>();
        for (var mobs : side.mobsByType().values()) {
            long count = mobs.stream().filter(mob -> mob.wave == wave).count();
            if (count > 0) lore.add(styled(Component.text(count + "x ").append(name(mobs.getFirst()))));
        }
        return lore;
    }

}
