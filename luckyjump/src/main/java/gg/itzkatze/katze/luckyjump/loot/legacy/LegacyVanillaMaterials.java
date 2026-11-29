package gg.itzkatze.katze.luckyjump.loot.legacy;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.inventory.ItemStack;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

@SuppressWarnings("deprecation")
final class LegacyVanillaMaterials {
    private static final int LEGACY_DATA_VERSION = 99;
    private static final int MAX_CACHED_VARIANTS = 4096;
    private static final Map<VariantKey, Optional<Item>> ITEMS = new ConcurrentHashMap<>();
    private static final Map<VariantKey, Optional<Block>> BLOCKS = new ConcurrentHashMap<>();
    private static final Properties BLOCK_IDS = blockIds();
    private static final Map<Integer, Material> LEGACY_BLOCKS = Arrays.stream(Material.values()).filter(Material::isLegacy)
            .filter(material -> material.getId() <= 255)
            .collect(Collectors.toUnmodifiableMap(Material::getId, material -> material, (first, second) -> first));

    private LegacyVanillaMaterials() {}

    enum ItemUse {VANILLA, LUCKY_BLOCK, LOOT_CHEST}

    record Item(Material material, ItemStack converted, ItemUse use) {
        Item(Material material, ItemStack converted) {this(material, converted, ItemUse.VANILLA);}

        ItemStack stack() {
            ItemStack item = converted == null ? new ItemStack(material) : converted.clone();
            if (use == ItemUse.LUCKY_BLOCK) LuckyBlockService.markPortable(item);
            if (use == ItemUse.LOOT_CHEST) LegacyLootChest.mark(item);
            return item;
        }
    }

    record Block(Material material, BlockData converted) {
        BlockData data() {return converted == null ? material.createBlockData() : converted.clone();}
    }

    record Variants<T>(List<T> values) {
        T first() {return values.getFirst();}
        T roll(RandomGenerator random) {return values.size() == 1 ? first() : values.get(random.nextInt(values.size()));}
    }

    static <T> Variants<T> variants(String raw, Function<String, T> resolver) {
        return new Variants<>(damageChoices(raw, 0).stream().map(resolver).toList());
    }

    static List<String> damageChoices(String raw) {return damageChoices(raw, 0);}

    private static List<String> damageChoices(String raw, int depth) {
        if (raw == null) return java.util.Collections.singletonList(null);
        if (depth > 8) throw new IllegalArgumentException("Legacy material variants exceed eight levels of nesting");
        String value = raw.strip();
        if (value.equals("#randSpawnEggDamage")) {
            return java.util.stream.IntStream.of(50, 51, 52, 54, 55, 56, 57, 58, 59, 60, 61, 62, 65, 66, 67, 68,
                    90, 91, 92, 93, 94, 95, 96, 98, 100, 101, 120).mapToObj(Integer::toString).toList();
        }
        if (value.equals("#randPotionDamage")) {
            var potions = new ArrayList<String>(84);
            for (int base = 1; base <= 14; base++) {
                for (int modifier : new int[]{0, 32, 64}) {
                    potions.add(Integer.toString(base + modifier));
                    potions.add(Integer.toString(base + modifier + 16384));
                }
            }
            return potions;
        }
        if (value.startsWith("#randList(") && value.endsWith(")")) {
            var choices = new ArrayList<String>();
            for (String option : LegacyLuckyBlockParser.split(value.substring(10, value.length() - 1), ',')) {
                choices.addAll(damageChoices(option, depth + 1));
                if (choices.size() > 64) throw new IllegalArgumentException("Too many legacy material variants");
            }
            return choices;
        }
        if (!value.startsWith("#rand")) return List.of(value);
        var range = LegacyEntityActions.IntRange.parse(value, 0, Short.MAX_VALUE);
        if (range.max() - range.min() >= 64) throw new IllegalArgumentException("Too many legacy material variants");
        return java.util.stream.IntStream.rangeClosed(range.min(), range.max()).mapToObj(Integer::toString).toList();
    }

    static Item item(String id, String damage) {
        String name = vanillaName(id);
        int metadata = metadata(damage, Short.MAX_VALUE);
        if (Bukkit.getServer() != null) {
            var key = new VariantKey(name, metadata);
            var fixed = cached(ITEMS, key, LegacyVanillaMaterials::migrateItem);
            if (fixed.isPresent()) return fixed.get();
        }
        if (metadata != 0) throw new IllegalArgumentException("Unknown legacy item variant " + id + ":" + metadata);
        Material material = Material.matchMaterial(name);
        if (material == null || material.isLegacy() || isAir(material)) throw new IllegalArgumentException("Unknown material: " + id);
        return new Item(material, null);
    }

    private static Optional<Item> migrateItem(VariantKey key) {
        int metadata = key.metadata();
        var serialized = new JsonObject();
        if (key.name().matches("[0-9]+")) serialized.addProperty("id", Integer.parseInt(key.name()));
        else serialized.addProperty("id", "minecraft:" + key.name());
        serialized.addProperty("Damage", metadata);
        serialized.addProperty("Count", 1);
        serialized.add("tag", new JsonObject());
        serialized.addProperty("DataVersion", LEGACY_DATA_VERSION);
        try {
            ItemStack migrated = Bukkit.getUnsafe().deserializeItemFromJson(serialized);
            if (!migrated.isEmpty()) return Optional.of(new Item(migrated.getType(), migrated));
        } catch (IllegalArgumentException ignored) {
            // Legacy material data also covers old block items rejected by the item codec.
        }
        var numeric = key.name().matches("[0-9]+") ? key.name() : BLOCK_IDS.getProperty(key.name());
        if (numeric != null && metadata <= 15) {
            var legacy = LEGACY_BLOCKS.get(Integer.parseInt(numeric));
            if (legacy != null && legacy != Material.LEGACY_AIR) {
                var material = Bukkit.getUnsafe().fromLegacy(new org.bukkit.material.MaterialData(legacy, (byte) metadata), true);
                if (material != null && !material.isLegacy() && !isAir(material) && material.isItem()) return Optional.of(new Item(material, null));
            }
        }
        return Optional.empty();
    }

    static Block block(String id, String damage) {
        String name = vanillaName(id);
        int metadata = metadata(damage, 15);
        String oldId = name.matches("[0-9]+") ? name : BLOCK_IDS.getProperty(name);
        if (oldId != null && Bukkit.getServer() != null) {
            var fixed = cached(BLOCKS, new VariantKey(oldId, metadata), LegacyVanillaMaterials::migrateBlock);
            if (fixed.isPresent()) return fixed.get();
        }
        if (metadata != 0) throw new IllegalArgumentException("Unknown legacy block variant " + id + ":" + metadata);
        Material material = Material.matchMaterial(name);
        if (material == null || material.isLegacy()) throw new IllegalArgumentException("Unknown material: " + id);
        return checked(material, null);
    }

    private static Optional<Block> migrateBlock(VariantKey key) {
        int numeric = Integer.parseInt(key.name());
        Material legacy = LEGACY_BLOCKS.get(numeric);
        if (legacy == null) return Optional.empty();
        if (numeric == 0) return Optional.of(new Block(Material.AIR, null));
        if (numeric == 144) return Optional.of(skull(key.metadata()));
        BlockData data = Bukkit.getUnsafe().fromLegacy(legacy, (byte) key.metadata());
        return data == null || isAir(data.getMaterial()) ? Optional.empty() : Optional.of(checked(data.getMaterial(), data));
    }

    private static <T> Optional<T> cached(Map<VariantKey, Optional<T>> cache, VariantKey key, Function<VariantKey, Optional<T>> loader) {
        var existing = cache.get(key);
        if (existing != null) return existing;
        return cache.size() < MAX_CACHED_VARIANTS ? cache.computeIfAbsent(key, loader) : loader.apply(key);
    }

    private record VariantKey(String name, int metadata) {}

    private static Block skull(int metadata) {
        BlockFace facing = switch (metadata & 7) {
            case 2 -> BlockFace.NORTH;
            case 3 -> BlockFace.SOUTH;
            case 4 -> BlockFace.WEST;
            case 5 -> BlockFace.EAST;
            default -> null;
        };
        // The old tile entity carries the head type. Its default is a skeleton skull.
        if (facing == null) return new Block(Material.SKELETON_SKULL, null);
        var data = (Directional) Material.SKELETON_WALL_SKULL.createBlockData();
        data.setFacing(facing);
        return new Block(Material.SKELETON_WALL_SKULL, data);
    }

    private static Block checked(Material material, BlockData data) {
        if (material == Material.COMMAND_BLOCK || material == Material.CHAIN_COMMAND_BLOCK
                || material == Material.REPEATING_COMMAND_BLOCK || material == Material.STRUCTURE_BLOCK || material == Material.JIGSAW) {
            throw new IllegalArgumentException("Unsupported unsafe structure block");
        }
        return new Block(material, data);
    }

    static boolean isVanilla(String id) {return id != null && id.strip().toLowerCase(Locale.ROOT).matches("(?:minecraft:)?[a-z0-9_]+");}

    private static String vanillaName(String id) {
        if (!isVanilla(id)) throw new IllegalArgumentException("Unsupported item ID: " + id);
        return id.strip().toLowerCase(Locale.ROOT).replaceFirst("^minecraft:", "");
    }

    private static int metadata(String raw, int max) {
        if (raw == null) return 0;
        int value = Integer.parseInt(raw.strip().replaceFirst("[bBsS]$", ""));
        if (value < 0 || value > max) throw new IllegalArgumentException("Unsupported legacy damage value");
        return value;
    }

    private static boolean isAir(Material material) {
        return material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR;
    }

    private static Properties blockIds() {
        var ids = new Properties();
        try (var input = LegacyVanillaMaterials.class.getResourceAsStream("/luckyjump/legacy-block-ids.properties")) {
            if (input == null) throw new IOException("Missing vanilla legacy block IDs");
            ids.load(input);
            return ids;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
