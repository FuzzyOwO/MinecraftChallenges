package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

public final class FinisherItems {

    private final List<Supplier<ItemStack>> items;

    public FinisherItems(List<Supplier<ItemStack>> items) {
        if (items == null || items.isEmpty() || items.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("At least one finisher item factory is required");
        }
        this.items = List.copyOf(items);
    }

    public ItemStack choose(RandomGenerator random) {
        ItemStack item = Objects.requireNonNull(items.get(random.nextInt(items.size())).get(), "Finisher factory returned null");
        return item.clone();
    }

    public List<Supplier<ItemStack>> entries() {return items;}

}
