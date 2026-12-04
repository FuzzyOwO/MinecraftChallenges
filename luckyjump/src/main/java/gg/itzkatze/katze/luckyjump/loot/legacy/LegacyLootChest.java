package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTables;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class LegacyLootChest {
    private static final NamespacedKey LOOT = new NamespacedKey("katzegames", "legacy_loot_chest");
    private static final Map<String, LootTables> TABLES = Map.of(
            "dungeonchest", LootTables.SIMPLE_DUNGEON, "bonuschest", LootTables.SPAWN_BONUS_CHEST,
            "villageblacksmith", LootTables.VILLAGE_WEAPONSMITH, "netherfortress", LootTables.NETHER_BRIDGE,
            "strongholdcorridor", LootTables.STRONGHOLD_CORRIDOR, "strongholdlibrary", LootTables.STRONGHOLD_LIBRARY,
            "mineshaftcorridor", LootTables.ABANDONED_MINESHAFT);

    private LegacyLootChest() {}

    static void mark(ItemStack stack) {
        stack.editPersistentDataContainer(tags -> tags.set(LOOT, PersistentDataType.STRING, "dungeonchest"));
    }

    static void configure(ItemMeta meta, String type) {
        if (type != null && meta.getPersistentDataContainer().has(LOOT, PersistentDataType.STRING)) {
            meta.getPersistentDataContainer().set(LOOT, PersistentDataType.STRING, type.toLowerCase(Locale.ROOT));
        }
    }

    public static boolean portable(ItemStack item) {
        return item != null && item.getType() == Material.CHEST && item.getPersistentDataContainer().has(LOOT, PersistentDataType.STRING);
    }

    public static void open(Player player, ItemStack item) {
        String key = item.getPersistentDataContainer().getOrDefault(LOOT, PersistentDataType.STRING, "dungeonchest");
        var table = TABLES.getOrDefault(key, LootTables.SIMPLE_DUNGEON).getLootTable();
        var location = player.getLocation();
        for (ItemStack reward : table.populateLoot(ThreadLocalRandom.current(), new LootContext.Builder(location).build())) {
            player.getInventory().addItem(reward).values().forEach(left -> location.getWorld().dropItemNaturally(location, left));
        }
    }
}
