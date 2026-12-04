package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker.Position;
import org.bukkit.NamespacedKey;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

public record RandomLuckyBlocks(List<Variant> variants) {
    public RandomLuckyBlocks {
        variants = List.copyOf(variants);
        if (variants.isEmpty()) throw new IllegalArgumentException("Random Lucky Blocks require at least one archive");
    }

    public Variant at(UUID round, Position position) {
        // The snapshot keeps archive order. Coordinates and the round UUID make assignment independent of chunk load order.
        return choose(new Random(seed(round, position)));
    }

    private static long seed(UUID round, Position position) {
        return round.getMostSignificantBits() ^ round.getLeastSignificantBits() ^ position.worldId().getMostSignificantBits()
                ^ position.worldId().getLeastSignificantBits() ^ (position.x() * 341873128712L)
                ^ (position.z() * 132897987541L) ^ (position.y() * 439287416203L);
    }

    public Variant choose(RandomGenerator random) {return variants.get(random.nextInt(variants.size()));}

    public record Variant(String archive, LuckyDrops drops, NamespacedKey blockModel) {}
}
