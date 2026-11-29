package gg.itzkatze.katze.luckyjump;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import gg.itzkatze.katze.luckyjump.loot.DeathLootStore;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public final class LuckyJumpLootSnapshot {

    private static final Gson GSON = new Gson();

    private LuckyJumpLootSnapshot() {}

    public static JsonObject capture(BlockMutationTracker tracker, LuckyBlockService blocks, DeathLootStore store) {
        return capture(tracker, blocks, store, ItemStack::serializeAsBytes);
    }

    public static JsonObject capture(
            BlockMutationTracker tracker, LuckyBlockService blocks, DeathLootStore store,
            Function<ItemStack, byte[]> encoder
    ) {
        List<DeathBlock> deathBlocks = blocks.deathBlocks().entrySet().stream().map(e -> new DeathBlock(e.getKey(), e.getValue())).toList();
        List<Incident> incidents = store.incidents().entrySet().stream().map(e -> new Incident(e.getKey(), e.getValue())).toList();
        List<Loot> loot = new ArrayList<>();
        store.snapshot().forEach((id, items) -> {
            List<String> encoded = new ArrayList<>();
            for (ItemStack item : items) encoded.add(item == null || item.isEmpty() ? "" : Base64.getEncoder().encodeToString(encoder.apply(item)));
            loot.add(new Loot(id, List.copyOf(encoded)));
        });
        return GSON.toJsonTree(new State(1, List.copyOf(tracker.snapshot()), List.copyOf(blocks.originals()), deathBlocks, incidents, loot)).getAsJsonObject();
    }

    public static void restore(JsonObject json, BlockMutationTracker tracker, LuckyBlockService blocks, DeathLootStore store) {
        restore(json, tracker, blocks, store, ItemStack::deserializeBytes);
    }

    public static void restore(
            JsonObject json, BlockMutationTracker tracker, LuckyBlockService blocks, DeathLootStore store,
            Function<byte[], ItemStack> decoder
    ) {
        if (!tracker.canRestore() || !blocks.canRestore() || !store.canRestore()) throw new IllegalStateException(
                "Recovery requires fresh state and can only be applied once");
        State state = GSON.fromJson(Objects.requireNonNull(json), State.class);
        if (state == null || state.version() != 1 || state.mutable() == null || state.originals() == null || state.deathBlocks() == null
                || state.incidents() == null || state.loot() == null) throw new IllegalArgumentException("Incomplete loot recovery state");
        Set<BlockMutationTracker.Position> mutable = positions(state.mutable());
        Set<BlockMutationTracker.Position> originals = positions(state.originals());
        Map<BlockMutationTracker.Position, UUID> deathBlocks = new HashMap<>();
        for (DeathBlock entry : state.deathBlocks()) {
            if (entry == null || !valid(entry.position()) || entry.lootId() == null || deathBlocks.putIfAbsent(entry.position(), entry.lootId()) != null)
                throw new IllegalArgumentException("Invalid death block identity");
        }
        if (!Collections.disjoint(originals, deathBlocks.keySet()) || !Collections.disjoint(mutable, originals)) throw new IllegalArgumentException(
                "Overlapping block identities");
        Map<UUID, UUID> incidents = new LinkedHashMap<>();
        for (Incident entry : state.incidents()) {
            if (entry == null || entry.incidentId() == null || entry.lootId() == null || incidents.putIfAbsent(entry.incidentId(), entry.lootId()) != null)
                throw new IllegalArgumentException("Invalid loot incident");
        }
        if (new HashSet<>(incidents.values()).size() != incidents.size()) throw new IllegalArgumentException("Duplicate loot ownership");
        Map<UUID, List<ItemStack>> loot = new LinkedHashMap<>();
        for (Loot entry : state.loot()) {
            if (entry == null || entry.lootId() == null || entry.items() == null || loot.containsKey(entry.lootId())) throw new IllegalArgumentException(
                    "Invalid loot contents");
            List<ItemStack> items = new ArrayList<>();
            for (String encoded : entry.items()) {
                if (encoded == null) throw new IllegalArgumentException("Invalid item encoding");
                items.add(encoded.isEmpty() ? null : Objects.requireNonNull(decoder.apply(Base64.getDecoder().decode(encoded))));
            }
            loot.put(entry.lootId(), items);
        }
        if (!incidents.values().containsAll(loot.keySet()) || !loot.keySet().containsAll(deathBlocks.values())
                || new HashSet<>(deathBlocks.values()).size() != deathBlocks.size()) throw new IllegalArgumentException("Invalid death loot references");
        tracker.restore(mutable);
        store.restore(incidents, loot);
        blocks.restore(originals, deathBlocks);
    }

    private static Set<BlockMutationTracker.Position> positions(List<BlockMutationTracker.Position> positions) {
        Set<BlockMutationTracker.Position> result = new HashSet<>();
        for (BlockMutationTracker.Position position : positions)
            if (!valid(position) || !result.add(position)) throw new IllegalArgumentException("Invalid block position");
        return result;
    }

    private static boolean valid(BlockMutationTracker.Position position) {return position != null && position.worldId() != null;}

    public record DeathBlock(BlockMutationTracker.Position position, UUID lootId) {}

    public record Incident(UUID incidentId, UUID lootId) {}

    public record Loot(UUID lootId, List<String> items) {}

    public record State(int version, List<BlockMutationTracker.Position> mutable, List<BlockMutationTracker.Position> originals,
                        List<DeathBlock> deathBlocks, List<Incident> incidents, List<Loot> loot) {}

}

