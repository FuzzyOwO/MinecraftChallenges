package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTables;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

final class LegacyChestContents {
    private static final Map<String, LootTables> STANDARD_TABLES = Map.of(
            "#chestDungeonChest", LootTables.SIMPLE_DUNGEON,
            "#chestVillageBlacksmith", LootTables.VILLAGE_WEAPONSMITH,
            "#chestBonusChest", LootTables.SPAWN_BONUS_CHEST);

    private LegacyChestContents() {}

    static BiConsumer<BlockState, LuckyDropContext> compile(String raw, BiFunction<String, String, ItemStack> factory,
                                                            BiFunction<String, String, Material> material, Consumer<String> note) {
        var payload = LegacyItemMetadata.compound(raw);
        if (!payload.keySet().equals(java.util.Set.of("Items"))) throw new IllegalArgumentException("Unsupported legacy chest payload");
        var contents = payload.get("Items");
        var table = STANDARD_TABLES.get(contents);
        if (table != null) return (state, context) -> ((Chest) state).setLootTable(table.getLootTable(), context.random().nextLong());

        boolean weighted = contents.startsWith("#chest(") && contents.endsWith(")");
        int draws = 0;
        if (weighted) {
            var options = LegacyItemMetadata.compound(contents.substring(6));
            draws = LegacyEntityActions.IntRange.parse(options.getOrDefault("maxTotalAmount", "8"), 1, 27).max();
            contents = options.get("contents");
        }
        var entries = new ArrayList<Entry>();
        for (String row : LegacyItemMetadata.list(contents)) {
            var item = LegacyItemMetadata.compound(row.strip());
            String id = item.get("id");
            if (id == null) continue;
            String damage = item.get("Damage");
            try {
                material.apply(id, damage);
                int slot = weighted ? -1 : Integer.parseInt(item.getOrDefault("Slot", "-1"));
                if (slot < -1 || slot >= 27) throw new IllegalArgumentException("Legacy chest slot out of range");
                int weight = weighted ? LegacyEntityActions.IntRange.parse(item.getOrDefault("weight", "1"), 1, 1_000).max() : 1;
                var amount = weighted ? new LegacyEntityActions.IntRange(1,
                        LegacyEntityActions.IntRange.parse(item.getOrDefault("maxAmount", "1"), 1, 64).max())
                        : LegacyEntityActions.IntRange.parse(item.getOrDefault("Count", "1"), 1, 64);
                entries.add(new Entry(id, damage, slot, amount, weight, LegacyItemMetadata.parse(item.get("tag"))));
            } catch (IllegalArgumentException exception) {
                note.accept("Omitted unsupported chest item " + id);
            }
        }
        if (entries.isEmpty()) throw new IllegalArgumentException("Legacy chest has no supported contents");
        int selections = weighted ? draws : entries.size();
        int totalWeight = entries.stream().mapToInt(Entry::weight).sum();
        return (state, context) -> {
            var inventory = ((Chest) state).getSnapshotInventory();
            List<Integer> slots = new ArrayList<>(inventory.getSize());
            for (int slot = 0; slot < inventory.getSize(); slot++) slots.add(slot);
            for (int i = 0; i < selections && !slots.isEmpty(); i++) {
                Entry entry = weighted ? choose(entries, context.random().nextInt(totalWeight)) : entries.get(i);
                var stack = factory.apply(entry.id(), entry.damage());
                var meta = stack.getItemMeta();
                entry.metadata().apply(meta, stack.getType(), null, EquipmentSlotGroup.ANY, context.random());
                stack.setItemMeta(meta);
                LegacyText.personalize(stack, context.player().getName());
                stack.setAmount(Math.min(entry.amount().roll(context.random()), stack.getMaxStackSize()));
                int slot = entry.slot() >= 0 ? entry.slot() : slots.get(context.random().nextInt(slots.size()));
                inventory.setItem(slot, stack);
                slots.remove(Integer.valueOf(slot));
            }
        };
    }

    private static Entry choose(List<Entry> items, int draw) {
        for (Entry item : items) {
            if (draw < item.weight()) return item;
            draw -= item.weight();
        }
        throw new IllegalArgumentException("Legacy chest selection out of range");
    }

    private record Entry(String id, String damage, int slot, LegacyEntityActions.IntRange amount, int weight, LegacyItemMetadata metadata) {}
}
