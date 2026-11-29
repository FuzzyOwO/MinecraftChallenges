package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.random.RandomGenerator;

public interface LuckyDrop {

    String id();

    void apply(LuckyDropContext context);

    default List<ItemStack> testItems(RandomGenerator random) {return List.of();}

    default ItemStack testIcon(RandomGenerator random) {return testItems(random).getFirst();}

}
