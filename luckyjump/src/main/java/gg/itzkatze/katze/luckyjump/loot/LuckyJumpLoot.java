package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.loot.impl.BlessedPotion;
import gg.itzkatze.katze.luckyjump.loot.impl.ThrowingStars;
import gg.itzkatze.katze.luckyjump.loot.impl.ThrowableMilk;
import gg.itzkatze.katze.luckyjump.loot.impl.ParalysisPotion;
import gg.itzkatze.katze.luckyjump.loot.impl.TntBow;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import gg.itzkatze.katze.text.ItemTranslations;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.block.BrewingStand;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.SuspiciousStewMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

public final class LuckyJumpLoot {

    private LuckyJumpLoot() {}

    public static FinisherItems finishers() {
        return new FinisherItems(List.of(
                () -> new ItemStack(Material.GOLDEN_APPLE),
                () -> new ItemStack(Material.IRON_SWORD),
                LuckyJumpLoot::attackOrDefense
        ));
    }

    private static ItemStack attackOrDefense() {
        ItemStack chestplate = new ItemStack(Material.DIAMOND_CHESTPLATE);
        ItemMeta meta = chestplate.getItemMeta();
        meta.customName(Component.translatable("katze.luckyjump.item.attack_or_defense.name", NamedTextColor.DARK_RED, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        chestplate.setItemMeta(meta);
        chestplate.addUnsafeEnchantment(Enchantment.SHARPNESS, 6);
        chestplate.addUnsafeEnchantment(Enchantment.PROTECTION, 6);
        return chestplate;
    }

    private static ItemStack scoutPotion() {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setColor(Color.fromRGB(0xA394EF));
        meta.customName(lootText("scout_potion.name", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        meta.lore(List.of(
                lootText("scout_potion.night_vision", NamedTextColor.GREEN),
                lootText("scout_potion.saturation", NamedTextColor.GREEN),
                lootText("scout_potion.water_breathing", NamedTextColor.GREEN)));
        meta.addCustomEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 60 * 20, 0), false);
        meta.addCustomEffect(new PotionEffect(PotionEffectType.SATURATION, 1, 0), false);
        meta.addCustomEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 60 * 20, 0), false);
        item.setItemMeta(meta);
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        return item;
    }

    private static ItemStack catSoup() {
        ItemStack item = new ItemStack(Material.SUSPICIOUS_STEW);
        SuspiciousStewMeta meta = (SuspiciousStewMeta) item.getItemMeta();
        meta.customName(lootText("cat_soup.name", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        meta.lore(List.of(lootText("cat_soup.lore", NamedTextColor.GRAY)));
        meta.addCustomEffect(new PotionEffect(PotionEffectType.RESISTANCE, 12 * 20, 0), false);
        item.setItemMeta(meta);
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.SUSPICIOUS_STEW_EFFECTS).build());
        return item;
    }

    private static ItemStack cactusArmor(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.customName(lootText(name, NamedTextColor.DARK_GREEN).decorate(TextDecoration.BOLD));
        if (meta instanceof LeatherArmorMeta leather) leather.setColor(Color.fromRGB(0x338833));
        if (material == Material.CACTUS) meta.setMaxStackSize(1);
        item.setItemMeta(meta);
        if (material == Material.CACTUS) {
            item.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(EquipmentSlot.HEAD).damageOnHurt(true).build());
            item.setData(DataComponentTypes.MAX_DAMAGE, 55);
            item.setData(DataComponentTypes.DAMAGE, 0);
        }
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 10);
        item.addUnsafeEnchantment(Enchantment.THORNS, 11);
        return item;
    }

    private static Component lootText(String key, NamedTextColor color) {
        return Component.translatable("katze.luckyjump.item." + key, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack fireAspectBook() {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) item.getItemMeta();
        meta.addStoredEnchant(Enchantment.FIRE_ASPECT, 2, false);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack fireFlower() {
        ItemStack item = new ItemStack(Material.POPPY);
        ItemMeta meta = item.getItemMeta();
        meta.customName(lootText("fire_flower.name", NamedTextColor.RED).decorate(TextDecoration.BOLD));
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);
        return item;
    }

    public static LuckyDrops create(LuckyMobListener mobs) {
        return new LuckyDrops(List.of(
                itemDrop("iron_helmet", () -> new ItemStack(Material.IRON_HELMET)),
                itemDrop("iron_chestplate", () -> new ItemStack(Material.IRON_CHESTPLATE)),
                itemDrop("iron_leggings", () -> new ItemStack(Material.IRON_LEGGINGS)),
                itemDrop("iron_boots", () -> new ItemStack(Material.IRON_BOOTS)),
                itemDrop("cactus_helmet", () -> cactusArmor(Material.CACTUS, "cactus_helmet.name")),
                itemDrop("cactus_chestplate", () -> cactusArmor(Material.LEATHER_CHESTPLATE, "cactus_chestplate.name")),
                itemDrop("cactus_leggings", () -> cactusArmor(Material.LEATHER_LEGGINGS, "cactus_leggings.name")),
                itemDrop("cactus_boots", () -> cactusArmor(Material.LEATHER_BOOTS, "cactus_boots.name")),
                itemDrop("lucky_helmet", () -> luckyArmor(Material.DIAMOND_HELMET, "helmet.name")),
                itemDrop("lucky_chestplate", () -> luckyArmor(Material.DIAMOND_CHESTPLATE, "chestplate.name")),
                itemDrop("lucky_leggings", () -> luckyArmor(Material.DIAMOND_LEGGINGS, "leggings.name")),
                itemDrop("lucky_boots", () -> luckyArmor(Material.DIAMOND_BOOTS, "boots.name")),

                itemDrop("fire_flower", LuckyJumpLoot::fireFlower),
                itemBundle("tnt_bow", random -> List.of(TntBow.bow(), TntBow.arrows())),

                blockDrop("iron_block", Material.IRON_BLOCK),
                blockDrop("gold_block", Material.GOLD_BLOCK),
                blockDrop("emerald_block", Material.EMERALD_BLOCK),
                blockDrop("diamond_block", Material.DIAMOND_BLOCK),
                blockDrop("crafting_table", Material.CRAFTING_TABLE),
                blockDrop("anvil", Material.ANVIL),
                blockDrop("enchanting_table", Material.ENCHANTING_TABLE),
                brewingDrop("health_potions", () -> PotionType.HEALING),
                brewingDrop("damage_potions", () -> PotionType.HARMING),

                itemDrop("scout_potion", LuckyJumpLoot::scoutPotion),
                itemDrop("cat_soup", LuckyJumpLoot::catSoup),
                itemDrop("golden_apple", () -> new ItemStack(Material.GOLDEN_APPLE)),
                itemDrop("ice_star", () -> ThrowingStars.item(ThrowingStars.Kind.ICE)),
                itemDrop("poison_star", () -> ThrowingStars.item(ThrowingStars.Kind.POISON)),
                itemDrop("fire_star", () -> ThrowingStars.item(ThrowingStars.Kind.FIRE)),
                itemDrop("smoke_grenade", () -> ThrowingStars.item(ThrowingStars.Kind.SMOKE_GRENADE)),
                itemDrop("throwable_milk", ThrowableMilk::item),
                itemDrop("paralysis_potion", ParalysisPotion::item),
                itemBundle("blessed_potion", random -> List.of(BlessedPotion.create(random))),
                itemDrop("fire_aspect_book", LuckyJumpLoot::fireAspectBook),
                drop("example_cobweb", random -> List.of(new ItemStack(Material.COBWEB, 25)), ctx -> {
                    for (int x = -1; x <= 1; x++)
                        for (int y = 0; y <= 2; y++)
                            for (int z = -1; z <= 1; z++) {
                                if (Math.abs(x) != 1 && Math.abs(z) != 1 && y != 2) continue;
                                ctx.mutations().place(ctx.origin().clone().add(x, y, z).getBlock(), Bukkit.createBlockData(Material.COBWEB));
                            }
                }),
                new LuckyDrop() {
                    @Override public String id() {return "example_mob";}

                    @Override public ItemStack testIcon(RandomGenerator random) {
                        ItemStack icon = new ItemStack(Material.ZOMBIE_SPAWN_EGG);
                        ItemMeta meta = icon.getItemMeta();
                        meta.customName(lootText("admin_zombie.name", NamedTextColor.GREEN));
                        icon.setItemMeta(meta);
                        return icon;
                    }

                    @Override public void apply(LuckyDropContext ctx) {
                        Zombie mob = ctx.origin().getWorld().spawn(ctx.origin().clone().add(0.5, 1, 0.5), Zombie.class);
                        mob.customName(Component.text("Example Lucky Zombie"));
                        mob.setCustomNameVisible(true);
                        mobs.register(mob, id(), List.of(new ItemStack(Material.GOLDEN_APPLE)));
                    }
                }
        ));
    }

    private static ItemStack luckyArmor(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.customName(lootText(name, NamedTextColor.GREEN));
        meta.addEnchant(Enchantment.PROTECTION, 1, false);
        item.setItemMeta(meta);
        return item;
    }

    private static LuckyDrop itemDrop(String id, Supplier<ItemStack> item) {
        return itemBundle(id, random -> List.of(item.get()));
    }

    private static LuckyDrop itemBundle(String id, Function<RandomGenerator, List<ItemStack>> items) {
        return drop(id, items, ctx -> items.apply(ctx.random()).forEach(item -> dropItem(ctx, item)));
    }

    private static LuckyDrop blockDrop(String id, Material material) {
        return drop(id, random -> List.of(new ItemStack(material)), ctx ->
                ctx.mutations().place(ctx.origin().getBlock(), Bukkit.createBlockData(material)));
    }

    private static LuckyDrop brewingDrop(String id, Supplier<PotionType> type) {
        return drop(id, random -> {
                    ItemStack potion = brewedPotion(type.get());
                    return List.of(potion, potion.clone(), potion.clone(), new ItemStack(Material.BREWING_STAND));
                },
                ctx -> ctx.mutations().place(ctx.origin().getBlock(), Bukkit.createBlockData(Material.BREWING_STAND), state -> {
                    if (!(state instanceof BrewingStand stand)) throw new IllegalStateException("Expected brewing stand");
                    for (int slot = 0; slot < 3; slot++) stand.getSnapshotInventory().setItem(slot, brewedPotion(type.get()));
                }));
    }

    private static ItemStack brewedPotion(PotionType type) {
        ItemStack potion = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        meta.setBasePotionType(type);
        potion.setItemMeta(meta);
        return potion;
    }

    private static LuckyDrop drop(String id, Function<RandomGenerator, List<ItemStack>> items, Consumer<LuckyDropContext> effect) {
        return new LuckyDrop() {
            @Override public String id() {return id;}
            @Override public List<ItemStack> testItems(RandomGenerator random) {return items.apply(random);}
            @Override public void apply(LuckyDropContext ctx) {effect.accept(ctx);}
        };
    }

    private static void dropItem(LuckyDropContext ctx, ItemStack item) {
        ctx.origin().getWorld().dropItemNaturally(ctx.origin().clone().add(0.5, 0.5, 0.5), ItemTranslations.localize(item, ctx.player()));
    }
}
