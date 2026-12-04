package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyMobListenerTest {

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @Test
    void restoresPolicyOnlyForMatchingExistingEntity() {
        UUID worldId = UUID.randomUUID(), entityId = UUID.randomUUID(), removedId = UUID.randomUUID();
        World world = proxy(World.class, (p, m, a) -> m.getName().equals("getUID") ? worldId : null);
        LivingEntity entity = proxy(
                LivingEntity.class, (p, m, a) -> switch (m.getName()) {
                    case "getUniqueId" -> entityId;
                    case "getWorld" -> world;
                    case "getLocation" -> new Location(world, 33, 65, -2);
                    default -> null;
                }
        );
        LuckyMobListener original = new LuckyMobListener();
        original.register(entity, "custom", List.of(new Item(3)));
        Map<UUID, LuckyMobListener.SavedPolicy> snapshot = original.snapshot(id -> entityId.equals(id) ? entity : null);
        assertEquals(2, snapshot.get(entityId).chunkX());
        assertEquals(-1, snapshot.get(entityId).chunkZ());
        ((Item) snapshot.get(entityId).drops().getFirst()).value = 7;
        assertEquals(3, ((Item) original.snapshot(id -> entity).get(entityId).drops().getFirst()).value);
        LuckyMobListener restored = new LuckyMobListener();
        restored.restore(snapshot, id -> id.equals(entityId) ? entity : null);
        assertEquals(Map.of(entityId, "custom"), restored.policies());
        LuckyMobListener missing = new LuckyMobListener();
        missing.restore(snapshot, id -> null);
        assertTrue(missing.policies().isEmpty());
    }

    private static final class Item extends ItemStack {

        int value;

        Item(int value) {this.value = value;}

        @Override
        public Item clone() {return new Item(value);}

    }

}
