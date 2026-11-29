package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

public record LuckyDropContext(UUID roundId, Player player, Location origin, RandomGenerator random, BlockMutationTracker mutations,
                               Timeline timeline, Consumer<Block> spawnedLuckyBlock) {
    public LuckyDropContext(UUID roundId, Player player, Location origin, RandomGenerator random, BlockMutationTracker mutations,
                            Timeline timeline) {
        this(roundId, player, origin, random, mutations, timeline, block -> {});
    }

    public LuckyDropContext at(Location location) {
        return new LuckyDropContext(roundId, player, location, random, mutations, timeline, spawnedLuckyBlock);
    }

    @FunctionalInterface
    public interface Timeline {void schedule(long ticks, Runnable task);}
}
