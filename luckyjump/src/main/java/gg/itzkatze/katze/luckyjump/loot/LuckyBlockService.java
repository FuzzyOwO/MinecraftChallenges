package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.random.RandomGenerator;

public final class LuckyBlockService {
    private static final NamespacedKey PORTABLE = new NamespacedKey("katzegames", "luckyjump_portable_block");

    private final UUID roundId;
    private final LuckyDrops drops;
    private final RandomLuckyBlocks mixed;
    private final DeathLootStore deathLoot;
    private final BlockMutationTracker mutations;
    private final RandomGenerator random;
    private final BiConsumer<String, RuntimeException> errorHandler;
    private final LuckyDropContext.Timeline timeline;
    private final Function<BlockMutationTracker.Position, BlockMutationTracker.Position> coursePosition;
    private final Set<BlockMutationTracker.Position> originals = new HashSet<>();
    private final Map<BlockMutationTracker.Position, UUID> deathBlocks = new HashMap<>();
    private boolean restored;

    public LuckyBlockService(
            UUID roundId, LuckyDrops drops, DeathLootStore deathLoot, BlockMutationTracker mutations,
            RandomGenerator random, BiConsumer<String, RuntimeException> errorHandler
    ) {
        this(roundId, drops, deathLoot, mutations, random, errorHandler, (ticks, task) -> task.run());
    }

    public LuckyBlockService(
            UUID roundId, LuckyDrops drops, DeathLootStore deathLoot, BlockMutationTracker mutations,
            RandomGenerator random, BiConsumer<String, RuntimeException> errorHandler, LuckyDropContext.Timeline timeline
    ) {
        this(roundId, drops, deathLoot, mutations, random, errorHandler, timeline, null);
    }

    public LuckyBlockService(
            UUID roundId, LuckyDrops drops, DeathLootStore deathLoot, BlockMutationTracker mutations,
            RandomGenerator random, BiConsumer<String, RuntimeException> errorHandler, LuckyDropContext.Timeline timeline, RandomLuckyBlocks mixed
    ) {
        this(roundId, drops, deathLoot, mutations, random, errorHandler, timeline, mixed, position -> null);
    }

    public LuckyBlockService(
            UUID roundId, LuckyDrops drops, DeathLootStore deathLoot, BlockMutationTracker mutations,
            RandomGenerator random, BiConsumer<String, RuntimeException> errorHandler, LuckyDropContext.Timeline timeline, RandomLuckyBlocks mixed,
            Function<BlockMutationTracker.Position, BlockMutationTracker.Position> coursePosition
    ) {
        this.roundId = Objects.requireNonNull(roundId);
        this.coursePosition = Objects.requireNonNull(coursePosition);
        this.drops = Objects.requireNonNull(drops);
        this.mixed = mixed;
        this.deathLoot = Objects.requireNonNull(deathLoot);
        this.mutations = Objects.requireNonNull(mutations);
        this.random = Objects.requireNonNull(random);
        this.errorHandler = Objects.requireNonNull(errorHandler);
        this.timeline = Objects.requireNonNull(timeline);
    }

    public void registerOriginal(Block block) {registerOriginal(BlockMutationTracker.Position.of(block));}

    public void registerOriginal(BlockMutationTracker.Position position) {
        if (originals.add(Objects.requireNonNull(position))) showVariant(position);
    }

    private void showVariant(BlockMutationTracker.Position position) {
        if (mixed == null) return;
        var shared = coursePosition.apply(position);
        var model = mixed.at(roundId, shared == null ? position : shared).blockModel();
        if (model != null) mutations.showLuckyBlock(position, model);
    }

    public void refreshVisuals() {if (mixed != null) originals.forEach(this::showVariant);}

    public void registerSpawned(Block block) {
        if (block.getType() == Material.SPONGE && mutations.isMutable(block) && !isProtected(block)) {
            mutations.forget(block);
            registerOriginal(block);
        }
    }

    public static void markPortable(ItemStack item) {
        item.editPersistentDataContainer(tags -> tags.set(PORTABLE, PersistentDataType.BOOLEAN, true));
    }

    public static boolean portable(ItemStack item) {
        return item != null && item.getType() == Material.SPONGE && item.getPersistentDataContainer().has(PORTABLE);
    }

    public boolean registerDeathBlock(Block block, UUID lootId) {
        BlockMutationTracker.Position position = BlockMutationTracker.Position.of(block);
        if (originals.contains(position) || deathBlocks.containsKey(position)) return false;
        deathBlocks.put(position, Objects.requireNonNull(lootId));
        return true;
    }

    public boolean isProtected(Block block) {return isProtected(BlockMutationTracker.Position.of(block));}

    public boolean isProtected(BlockMutationTracker.Position position) {return originals.contains(position) || deathBlocks.containsKey(position);}

    public Set<BlockMutationTracker.Position> originals() {return Set.copyOf(originals);}

    public Map<BlockMutationTracker.Position, UUID> deathBlocks() {return Map.copyOf(deathBlocks);}

    public boolean canRestore() {return !restored && originals.isEmpty() && deathBlocks.isEmpty();}

    public void restore(Set<BlockMutationTracker.Position> originalPositions, Map<BlockMutationTracker.Position, UUID> deathPositions) {
        if (!canRestore()) throw new IllegalStateException("Lucky blocks can only be restored once into an empty service");
        if (!Collections.disjoint(originalPositions, deathPositions.keySet())) throw new IllegalArgumentException("Overlapping lucky block identities");
        originalPositions.forEach(this::registerOriginal);
        deathBlocks.putAll(deathPositions);
        restored = true;
    }

    public boolean open(Player player, Block block) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(block);
        BlockMutationTracker.Position position = BlockMutationTracker.Position.of(block);
        if (block.getType() != Material.SPONGE) return false;
        UUID lootId = deathBlocks.remove(position);
        if (lootId != null) {
            Optional<List<ItemStack>> items = deathLoot.consume(lootId);
            block.setType(Material.AIR, false);
            mutations.forget(block);
            items.ifPresent(contents -> contents
                    .stream()
                    .filter(item -> item != null && !item.isEmpty())
                    .forEach(item -> block.getWorld().dropItem(block.getLocation().add(0.5, 0.5, 0.5), item)));
            return true;
        }
        if (!originals.remove(position)) return false;
        block.setType(Material.AIR, false);
        mutations.forget(block);
        var shared = coursePosition.apply(position);
        var pack = mixed == null ? drops : mixed.at(roundId, shared == null ? position : shared).drops();
        applyReward(player, block.getLocation(), pack);
        return true;
    }

    public void openReward(Player player, Location origin) {
        applyReward(player, origin, mixed == null ? drops : mixed.choose(random).drops());
    }

    private void applyReward(Player player, Location origin, LuckyDrops selectedPack) {
        LuckyDrop selected = selectedPack.choose(random);
        try {selected.apply(new LuckyDropContext(roundId, player, origin, random, mutations, timeline, this::registerSpawned));} catch (RuntimeException exception) {
            errorHandler.accept(
                    selected.id(),
                    exception
            );
        }
    }

}


