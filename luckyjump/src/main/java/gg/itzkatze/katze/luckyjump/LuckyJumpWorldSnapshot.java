package gg.itzkatze.katze.luckyjump;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import gg.itzkatze.katze.luckyjump.loot.LuckyMobListener;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpWorlds;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The saved worlds remain authoritative for blocks, containers and item entities.
 */
public final class LuckyJumpWorldSnapshot {

    private static final Gson GSON = new Gson();

    private LuckyJumpWorldSnapshot() {}

    public static JsonObject capture(LuckyJumpWorlds worlds, BlockMutationTracker tracker, LuckyMobListener mobs) {
        if (!worlds.ready()) throw new IllegalStateException("LuckyJump worlds are not ready to save");
        Map<UUID, World> known = worldMap(worlds);
        List<MutableBlock> blocks = new ArrayList<>();
        for (BlockMutationTracker.Position position : tracker.snapshot()) {
            World world = requireWorld(known, position.worldId());
            Block block = world.getBlockAt(position.x(), position.y(), position.z());
            if (!worlds.withinBounds(block)) throw new IllegalStateException("Mutable block lies outside the saved round");
            BlockState state = block.getState();
            List<String> items = state instanceof InventoryHolder holder ? encode(holder.getInventory().getContents()) : null;
            ItemStack custom = tracker.customDrop(block);
            String customItem = custom == null ? null : Base64.getEncoder().encodeToString(custom.serializeAsBytes());
            blocks.add(new MutableBlock(position, block.getBlockData().getAsString(), items, customItem));
        }
        List<Mob> policies = new ArrayList<>();
        mobs.snapshot(Bukkit::getEntity).forEach((id, policy) -> {
            requireWorld(known, policy.worldId());
            policies.add(new Mob(id, policy.worldId(), policy.chunkX(), policy.chunkZ(), policy.id(), encode(policy.drops().toArray(ItemStack[]::new))));
        });
        for (World world : worlds.worlds()) world.save();
        return GSON.toJsonTree(new State(1, blocks, policies)).getAsJsonObject();
    }

    public static void restore(JsonObject json, LuckyJumpWorlds worlds, BlockMutationTracker tracker, LuckyMobListener mobs) {
        if (!worlds.ready()) throw new IllegalStateException("Saved LuckyJump worlds are not attached");
        State state = GSON.fromJson(Objects.requireNonNull(json), State.class);
        if (state == null || state.version() != 1 || state.blocks() == null || state.mobs() == null) throw new IllegalArgumentException("Invalid world snapshot");
        Map<UUID, World> known = worldMap(worlds);
        Set<BlockMutationTracker.Position> positions = new HashSet<>();
        Map<Block, ItemStack> customBlocks = new HashMap<>();
        for (MutableBlock saved : state.blocks()) {
            if (saved == null || saved.position() == null || saved.blockData() == null || saved.blockData().isBlank() || !positions.add(saved.position())) {
                throw new IllegalArgumentException("Invalid mutable block snapshot");
            }
            Bukkit.createBlockData(saved.blockData());
            World world = requireWorld(known, saved.position().worldId());
            Block block = world.getBlockAt(saved.position().x(), saved.position().y(), saved.position().z());
            if (!worlds.withinBounds(block)) throw new IllegalArgumentException("Mutable block outside saved world");
            if (saved.inventory() != null) decode(saved.inventory());
            if (saved.customItem() != null) {
                var item = ItemStack.deserializeBytes(Base64.getDecoder().decode(saved.customItem()));
                if (!BlockMutationTracker.matchesCustomBlock(block, item)) {
                    throw new IllegalArgumentException("Invalid saved custom block identity");
                }
                customBlocks.put(block, item);
            }
        }
        if (!positions.equals(tracker.snapshot())) throw new IllegalArgumentException("Mutable block identities do not match saved loot state");
        Map<UUID, LuckyMobListener.SavedPolicy> policies = new HashMap<>();
        for (Mob saved : state.mobs()) {
            if (saved == null || saved.id() == null || saved.worldId() == null || saved.drops() == null
                    || Math.abs((long) saved.chunkX()) > 1_875_000 || Math.abs((long) saved.chunkZ()) > 1_875_000) {
                throw new IllegalArgumentException("Invalid saved custom mob");
            }
            requireWorld(known, saved.worldId());
            LuckyMobListener.SavedPolicy policy = new LuckyMobListener.SavedPolicy(
                    saved.worldId(),
                    saved.chunkX(),
                    saved.chunkZ(),
                    saved.policyId(),
                    decode(saved.drops())
            );
            if (policies.putIfAbsent(saved.id(), policy) != null) throw new IllegalArgumentException("Duplicate saved mob identity");
        }
        for (LuckyMobListener.SavedPolicy policy : policies.values()) {
            requireWorld(known, policy.worldId()).getChunkAt(policy.chunkX(), policy.chunkZ()).load();
        }
        mobs.restore(policies, Bukkit::getEntity);
        customBlocks.forEach(tracker::recordCustom);
    }

    private static Map<UUID, World> worldMap(LuckyJumpWorlds worlds) {
        Map<UUID, World> result = new HashMap<>();
        for (World world : worlds.worlds()) {
            if (result.putIfAbsent(world.getUID(), world) != null) throw new IllegalStateException("Duplicate world identity");
        }
        return result;
    }

    private static World requireWorld(Map<UUID, World> worlds, UUID id) {
        World world = worlds.get(id);
        if (world == null) throw new IllegalArgumentException("Saved entity or block references an unknown world: " + id);
        return world;
    }

    private static List<String> encode(ItemStack[] items) {
        List<String> result = new ArrayList<>(items.length);
        for (ItemStack item : items) result.add(item == null || item.isEmpty() ? "" : Base64.getEncoder().encodeToString(item.serializeAsBytes()));
        return List.copyOf(result);
    }

    private static List<ItemStack> decode(List<String> data) {
        List<ItemStack> result = new ArrayList<>(data.size());
        for (String item : data) {
            if (item == null) throw new IllegalArgumentException("Invalid inventory snapshot");
            result.add(item.isEmpty() ? null : Objects.requireNonNull(ItemStack.deserializeBytes(Base64.getDecoder().decode(item))));
        }
        return result;
    }

    public record MutableBlock(BlockMutationTracker.Position position, String blockData, List<String> inventory, String customItem) {}

    public record Mob(UUID id, UUID worldId, int chunkX, int chunkZ, String policyId, List<String> drops) {}

    public record State(int version, List<MutableBlock> blocks, List<Mob> mobs) {}

}

