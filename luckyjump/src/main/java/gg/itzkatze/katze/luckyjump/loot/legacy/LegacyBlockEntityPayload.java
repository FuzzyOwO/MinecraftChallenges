package gg.itzkatze.katze.luckyjump.loot.legacy;

import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Banner;
import org.bukkit.block.Beacon;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

final class LegacyBlockEntityPayload {
    private LegacyBlockEntityPayload() {}

    static BiConsumer<BlockState, LuckyDropContext> compile(String raw, List<Material> blocks,
                                                            BiFunction<String, String, ItemStack> items,
                                                            BiFunction<String, String, Material> materials, Consumer<String> note) {
        if (blocks.stream().allMatch(block -> block == Material.CHEST || block == Material.TRAPPED_CHEST)) {
            return LegacyChestContents.compile(raw, items, materials, note);
        }
        if (blocks.stream().allMatch(block -> block.name().endsWith("_BANNER"))) {
            var patterns = LegacyBannerPatterns.parse(LegacyItemMetadata.compound(raw));
            return (state, context) -> ((Banner) state).setPatterns(patterns.roll(context.random()));
        }
        if (blocks.stream().allMatch(block -> block == Material.BEACON)) {
            var fields = LegacyItemMetadata.compound(raw);
            String primary = LegacyItemEffects.vanillaEffectId(fields.getOrDefault("Primary", "0"));
            String secondary = LegacyItemEffects.vanillaEffectId(fields.getOrDefault("Secondary", "0"));
            return (state, context) -> {
                var beacon = (Beacon) state;
                PotionEffectType primaryEffect = primary == null ? null : Registry.MOB_EFFECT.get(NamespacedKey.fromString(primary));
                PotionEffectType secondaryEffect = secondary == null ? null : Registry.MOB_EFFECT.get(NamespacedKey.fromString(secondary));
                beacon.setPrimaryEffect(primaryEffect);
                beacon.setSecondaryEffect(secondaryEffect);
            };
        }
        if (blocks.stream().allMatch(block -> block == Material.SPAWNER)) {
            var fields = LegacyItemMetadata.compound(raw);
            var type = LegacyEntityActions.livingType(fields.getOrDefault("EntityId", "Pig"));
            Integer delay = fields.containsKey("Delay") ? Math.clamp(Integer.parseInt(fields.get("Delay").replaceFirst("[sSbB]$", "")), -1, 1200) : null;
            if (!Set.of("EntityId", "Delay").containsAll(fields.keySet())) {
                note.accept("Used the primary mob type for a legacy spawner");
            }
            return (state, context) -> {
                var spawner = (CreatureSpawner) state;
                spawner.setSpawnedType(type);
                if (delay != null) spawner.setDelay(delay);
            };
        }
        throw new IllegalArgumentException("Unsupported legacy block entity payload");
    }
}
