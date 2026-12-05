package gg.itzkatze.katze.luckyjump.world;

import gg.itzkatze.katze.KatzeGames;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class BlockMutationTracker {

    public static final Material TRANSPARENT_CARRIER = Material.WAXED_OXIDIZED_COPPER_GRATE;
    private static final Set<Material> BREAKABLE_FIRE = Set.of(Material.FIRE, Material.SOUL_FIRE);
    private static final NamespacedKey CUSTOM_BLOCK = new NamespacedKey("katzegames", "luckyjump_custom_block");
    private static final NamespacedKey TRANSPARENT_BLOCK = new NamespacedKey("katzegames", "luckyjump_transparent_block");

    private final Predicate<Block> withinBounds;
    private final Predicate<Block> specialProtected;
    private final BiPredicate<Block, Block> samePlayArea;
    private final Set<Position> mutable = new HashSet<>();
    private final Map<Position, ItemStack> customBlocks = new HashMap<>();
    private final Map<Position, ItemDisplay> customDisplays = new HashMap<>();
    private final Map<Position, NamespacedKey> luckyModels = new HashMap<>();
    private final Set<UUID> luckyModelViewers = new HashSet<>();
    private boolean restored;

    public BlockMutationTracker(Predicate<Block> withinBounds, Predicate<Block> specialProtected) {
        this(withinBounds, specialProtected, (origin, target) -> withinBounds.test(target));
    }

    public BlockMutationTracker(Predicate<Block> withinBounds, Predicate<Block> specialProtected, BiPredicate<Block, Block> samePlayArea) {
        this.withinBounds = Objects.requireNonNull(withinBounds);
        this.specialProtected = Objects.requireNonNull(specialProtected);
        this.samePlayArea = Objects.requireNonNull(samePlayArea);
    }

    public boolean place(Block block, BlockData data, Consumer<BlockState> initialize) {
        Objects.requireNonNull(data);
        Objects.requireNonNull(initialize);
        if (!mayMutate(block, MutationCause.PLACE)) return false;
        BlockState previous = block.getState();
        try {
            block.setBlockData(data, false);
            BlockState state = block.getState();
            initialize.accept(state);
            if (!state.update(true, false)) {
                previous.update(true, false);
                return false;
            }
            Position position = Position.of(block);
            mutable.add(position);
            forgetCustom(position);
            return true;
        } catch (RuntimeException failure) {
            previous.update(true, false);
            throw failure;
        }
    }

    public boolean place(Block block, BlockData data) {
        return place(block, data, blockState -> {});
    }

    public boolean placeCustom(Block block, BlockData data, ItemStack drop) {
        if (!place(block, data)) return false;
        recordCustom(block, drop);
        return true;
    }

    public static void markCustomItem(ItemStack item, boolean transparent) {
        item.editPersistentDataContainer(tags -> {
            tags.set(CUSTOM_BLOCK, PersistentDataType.BYTE, (byte) 1);
            if (transparent) tags.set(TRANSPARENT_BLOCK, PersistentDataType.BYTE, (byte) 1);
        });
    }

    public static boolean isCustomItem(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(CUSTOM_BLOCK, PersistentDataType.BYTE);
    }

    public static boolean matchesCustomBlock(Block block, ItemStack item) {
        return isCustomItem(item) && (block.getType() == item.getType()
                || block.getType() == TRANSPARENT_CARRIER && item.getPersistentDataContainer().has(TRANSPARENT_BLOCK, PersistentDataType.BYTE));
    }

    public void recordCustom(Block block, ItemStack drop) {
        Position position = Position.of(block);
        if (!mutable.contains(position) || !matchesCustomBlock(block, drop)) {
            throw new IllegalArgumentException("Invalid custom block drop");
        }
        ItemStack item = drop.clone();
        item.setAmount(1);
        forgetCustom(position);
        customBlocks.put(position, item);
        spawnDisplay(block, position, item);
    }

    public ItemStack customDrop(Block block) {
        ItemStack item = customBlocks.get(Position.of(block));
        return item == null ? null : item.clone();
    }

    public boolean isCustom(Block block) {return customBlocks.containsKey(Position.of(block));}

    private void spawnDisplay(Block block, Position position, ItemStack item) {
        ItemDisplay current = customDisplays.get(position);
        if ((current != null && current.isValid()) || !item.hasItemMeta() || !item.getItemMeta().hasItemModel()) return;
        var center = block.getLocation().add(0.5, 0.5, 0.5);
        boolean luckyModel = luckyModels.containsKey(position);
        ItemDisplay display = block.getWorld().spawn(center, ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            if (luckyModel) entity.setVisibleByDefault(false);
            entity.setItemStack(item);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            // The client samples the display's light from inside the opaque carrier block.
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.002f), new AxisAngle4f()));
        });
        customDisplays.put(position, display);
        if (luckyModel) for (UUID viewer : luckyModelViewers) {
            Player player = Bukkit.getPlayer(viewer);
            if (player != null) player.showEntity(KatzeGames.get(), display);
        }
    }

    public void setLuckyModelVisibility(Player player, boolean visible) {
        boolean changed = visible ? luckyModelViewers.add(player.getUniqueId()) : luckyModelViewers.remove(player.getUniqueId());
        if (!changed || !player.isOnline()) return;
        for (Position position : luckyModels.keySet()) {
            var display = customDisplays.get(position);
            if (display == null || !display.isValid()) continue;
            if (visible) player.showEntity(KatzeGames.get(), display);
            else player.hideEntity(KatzeGames.get(), display);
        }
    }

    public void showLuckyBlock(Position position, NamespacedKey model) {
        luckyModels.put(position, model);
        var world = Bukkit.getWorld(position.worldId());
        if (world != null && world.isChunkLoaded(position.x() >> 4, position.z() >> 4)) {
            spawnLuckyDisplay(world.getBlockAt(position.x(), position.y(), position.z()), position, model);
        }
    }

    private void spawnLuckyDisplay(Block block, Position position, NamespacedKey model) {
        var current = customDisplays.get(position);
        if (block.getType() != Material.SPONGE || current != null && current.isValid()) return;
        var item = new ItemStack(Material.SPONGE);
        item.editMeta(meta -> meta.setItemModel(model));
        spawnDisplay(block, position, item);
    }

    public void attachDisplays(Chunk chunk) {
        customBlocks.forEach((position, item) -> {
            if (inChunk(position, chunk)) spawnDisplay(chunk.getBlock(position.x() & 15, position.y(), position.z() & 15), position, item);
        });
        luckyModels.forEach((position, model) -> {
            if (inChunk(position, chunk)) spawnLuckyDisplay(chunk.getBlock(position.x() & 15, position.y(), position.z() & 15), position, model);
        });
    }

    public void detachDisplays(Chunk chunk) {
        customDisplays.entrySet().removeIf(entry -> {
            if (!inChunk(entry.getKey(), chunk)) return false;
            entry.getValue().remove();
            return true;
        });
    }

    private static boolean inChunk(Position position, Chunk chunk) {
        return position.worldId().equals(chunk.getWorld().getUID()) && (position.x() >> 4) == chunk.getX() && (position.z() >> 4) == chunk.getZ();
    }

    private void forgetCustom(Position position) {
        customBlocks.remove(position);
        ItemDisplay display = customDisplays.remove(position);
        if (display != null) display.remove();
    }

    public boolean isMutable(Block block) {return mutable.contains(Position.of(block));}

    public boolean mayBreak(Block block) {return mayMutate(block, MutationCause.PLAYER_BREAK);}

    public boolean inSamePlayArea(Block origin, Block target) {return samePlayArea.test(origin, target);}

    public boolean mayMutate(Block block, MutationCause cause) {
        if (!withinBounds.test(block) || specialProtected.test(block)) return false;
        if (cause == MutationCause.PLAYER_BREAK) return isMutable(block) || BREAKABLE_FIRE.contains(block.getType());
        if (cause != MutationCause.PLACE && isCustom(block)) return false;
        return isMutable(block) || block.isEmpty();
    }

    public boolean markPlaced(Block block) {
        if (!withinBounds.test(block) || specialProtected.test(block)) return false;
        return mutable.add(Position.of(block));
    }

    public void forget(Block block) {
        Position position = Position.of(block);
        luckyModels.remove(position);
        mutable.remove(position);
        forgetCustom(position);
    }

    public void clear() {
        mutable.clear();
        clearDisplays();
        customBlocks.clear();
        luckyModels.clear();
        restored = false;
    }

    public void clearDisplays() {
        customDisplays.values().forEach(ItemDisplay::remove);
        customDisplays.clear();
    }

    public Set<Position> snapshot() {return Collections.unmodifiableSet(new HashSet<>(mutable));}

    public void reset() {clear();}

    public boolean canRestore() {return !restored && mutable.isEmpty();}

    public void restore(Set<Position> positions) {
        if (!canRestore()) throw new IllegalStateException("Mutations can only be restored once into an empty tracker");
        mutable.addAll(Objects.requireNonNull(positions));
        restored = true;
    }

    public enum MutationCause {
        PLAYER_BREAK,
        PLACE,
        EXPLOSION,
        FIRE,
        FLUID,
        PISTON,
        ENTITY,
        PHYSICS
    }

    public record Position(UUID worldId, int x, int y, int z) {

        public static Position of(Block block) {
            return new Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

    }

}
