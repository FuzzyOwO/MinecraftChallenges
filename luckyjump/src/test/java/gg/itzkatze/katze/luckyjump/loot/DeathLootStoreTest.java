package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathLootStoreTest {

    @Test
    void incidentIsCapturedOnceAndConsumedOnce() {
        DeathLootStore store = new DeathLootStore();
        UUID incident = UUID.randomUUID();
        Item item = new Item(3);
        UUID id = store.create(incident, Arrays.asList(item, null));
        item.value = 9;
        assertEquals(id, store.create(incident, List.of(new Item(17))));
        List<ItemStack> stored = store.consume(id).orElseThrow();
        assertEquals(3, ((Item) stored.get(0)).value);
        assertNull(stored.get(1));
        assertTrue(store.consume(id).isEmpty());
        assertEquals(id, store.create(incident, List.of()));
        assertTrue(store.consume(id).isEmpty());
    }

    @Test
    void snapshotsAreDetachedAndEmptyLootIsValid() {
        DeathLootStore store = new DeathLootStore();
        UUID id = store.create(UUID.randomUUID(), List.of(new Item(5)));
        ((Item) store.snapshot().get(id).get(0)).value = 99;
        assertEquals(5, ((Item) store.consume(id).orElseThrow().get(0)).value);
        UUID empty = store.create(UUID.randomUUID(), List.of());
        assertTrue(store.consume(empty).orElseThrow().isEmpty());
    }

    @Test
    void restoresOwnershipWithoutReissuingConsumedLoot() {
        DeathLootStore original = new DeathLootStore();
        UUID consumedIncident = UUID.randomUUID();
        UUID consumed = original.create(consumedIncident, List.of(new Item(1)));
        original.consume(consumed);
        UUID liveIncident = UUID.randomUUID();
        UUID live = original.create(liveIncident, List.of(new Item(2)));
        DeathLootStore restored = new DeathLootStore(original.incidents(), original.snapshot());
        assertEquals(consumed, restored.create(consumedIncident, List.of(new Item(10))));
        assertTrue(restored.consume(consumed).isEmpty());
        assertEquals(2, ((Item) restored.consume(live).orElseThrow().get(0)).value);
    }

    private static final class Item extends ItemStack {

        private int value;

        private Item(int value) {this.value = value;}

        @Override
        public Item clone() {return new Item(value);}

    }

}
