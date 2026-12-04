package gg.itzkatze.katze.luckyjump.loot;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

public final class LuckyDrops {

    private final List<LuckyDrop> entries;
    private final double[] cumulativeWeights;

    public LuckyDrops(List<LuckyDrop> entries) {
        this(entries, null);
    }

    public LuckyDrops(List<LuckyDrop> entries, ToDoubleFunction<LuckyDrop> weight) {
        Objects.requireNonNull(entries, "entries");
        if (entries.isEmpty()) throw new IllegalArgumentException("At least one lucky drop is required");
        Set<String> ids = new HashSet<>();
        for (LuckyDrop entry : entries) {
            if (entry == null || entry.id() == null || entry.id().isBlank() || !ids.add(entry.id())) {
                throw new IllegalArgumentException("Lucky drops must have unique nonempty IDs");
            }
        }
        this.entries = List.copyOf(entries);
        this.cumulativeWeights = weight == null ? null : new double[entries.size()];
        if (weight != null) {
            double total = 0;
            for (int i = 0; i < entries.size(); i++) {
                double value = weight.applyAsDouble(this.entries.get(i));
                total += value;
                if (!(value > 0) || !Double.isFinite(total)) throw new IllegalArgumentException("Invalid lucky drop weight");
                cumulativeWeights[i] = total;
            }
        }
    }

    public LuckyDrop choose(RandomGenerator random) {
        if (cumulativeWeights == null) return entries.get(random.nextInt(entries.size()));
        double roll = random.nextDouble(cumulativeWeights[cumulativeWeights.length - 1]);
        for (int i = 0; i < cumulativeWeights.length - 1; i++) {
            if (roll < cumulativeWeights[i]) return entries.get(i);
        }
        return entries.getLast();
    }

    public List<LuckyDrop> entries() {return entries;}

}
