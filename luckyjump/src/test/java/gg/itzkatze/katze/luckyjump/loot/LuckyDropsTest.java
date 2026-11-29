package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyDropsTest {

    @Test
    void selectsEachRegisteredOutcomeAndRejectsInvalidRegistries() {
        Drop a = new Drop("a");
        Drop b = new Drop("b");
        LuckyDrops drops = new LuckyDrops(List.of(a, b));
        assertSame(a, drops.choose(new FixedRandom(0)));
        assertSame(b, drops.choose(new FixedRandom(1)));
        assertThrows(IllegalArgumentException.class, () -> new LuckyDrops(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new LuckyDrops(List.of(a, new Drop("a"))));
    }

    @Test
    void selectsImportedDropsByRelativeWeight() {
        Drop rare = new Drop("rare");
        Drop common = new Drop("common");
        var drops = new LuckyDrops(List.of(rare, common), drop -> drop == rare ? 0.5 : 1.5);
        assertSame(rare, drops.choose(new Random() {
            @Override public double nextDouble(double bound) {return 0.49;}
        }));
        assertSame(common, drops.choose(new Random() {
            @Override public double nextDouble(double bound) {return 0.5;}
        }));
    }

    @Test
    void finisherRewardIsClonedForEachSelection() {
        Item template = new Item(5);
        FinisherItems items = new FinisherItems(List.of(() -> template));
        Item first = (Item) items.choose(new FixedRandom(0));
        first.value = 8;
        assertEquals(5, ((Item) items.choose(new FixedRandom(0))).value);
        assertThrows(IllegalArgumentException.class, () -> new FinisherItems(List.of()));
    }

    private record Drop(String id) implements LuckyDrop {

        @Override
        public void apply(LuckyDropContext context) {}

    }

    private static final class FixedRandom extends Random {

        private final int index;

        FixedRandom(int index) {this.index = index;}

        @Override
        public int nextInt(int bound) {
            assertTrue(index < bound);
            return index;
        }

    }

    private static final class Item extends ItemStack {

        private int value;

        Item(int value) {this.value = value;}

        @Override
        public Item clone() {return new Item(value);}

    }

}
