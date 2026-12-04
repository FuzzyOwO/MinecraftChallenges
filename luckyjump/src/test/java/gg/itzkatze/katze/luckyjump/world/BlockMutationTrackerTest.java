package gg.itzkatze.katze.luckyjump.world;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockMutationTrackerTest {

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @Test
    void onlySuccessfulAllowedPlacementBecomesMutable() {
        UUID worldId = UUID.randomUUID();
        World world = proxy(World.class, (p, m, a) -> m.getName().equals("getUID") ? worldId : null);
        AtomicReference<Material> type = new AtomicReference<>(Material.AIR);
        BlockState state = proxy(BlockState.class, (p, m, a) -> m.getName().equals("update") ? true : null);
        BlockData data = proxy(BlockData.class, (p, m, a) -> null);
        Block block = proxy(
                Block.class, (p, m, a) -> switch (m.getName()) {
                    case "getWorld" -> world;
                    case "getX", "getY", "getZ" -> 0;
                    case "getType" -> type.get();
                    case "isEmpty" -> type.get() == Material.AIR;
                    case "getState" -> state;
                    case "setBlockData" -> {
                        type.set(Material.COBWEB);
                        yield null;
                    }
                    default -> null;
                }
        );
        BlockMutationTracker tracker = new BlockMutationTracker(b -> true, b -> false);
        assertFalse(tracker.isMutable(block));
        assertTrue(tracker.place(block, data, s -> {}));
        assertTrue(tracker.isMutable(block));
        assertTrue(tracker.mayBreak(block));
        BlockMutationTracker protectedTracker = new BlockMutationTracker(b -> true, b -> true);
        assertFalse(protectedTracker.place(block, data, s -> {}));
        assertFalse(protectedTracker.isMutable(block));
    }

    @Test
    void customBlockKeepsItsOwnDropAndCannotBeMovedByATerrainChange() {
        UUID worldId = UUID.randomUUID();
        AtomicReference<Display.Brightness> brightness = new AtomicReference<>();
        ItemDisplay display = proxy(ItemDisplay.class, (p, m, a) -> {
            if (m.getName().equals("setBrightness")) brightness.set((Display.Brightness) a[0]);
            return null;
        });
        World world = proxy(World.class, (p, m, a) -> switch (m.getName()) {
            case "getUID" -> worldId;
            case "spawn" -> {
                @SuppressWarnings("unchecked")
                Consumer<ItemDisplay> initialize = (Consumer<ItemDisplay>) a[2];
                initialize.accept(display);
                yield display;
            }
            default -> null;
        });
        Block block = proxy(Block.class, (p, m, a) -> switch (m.getName()) {
            case "getWorld" -> world;
            case "getLocation" -> new Location(world, 0, 0, 0);
            case "getX", "getY", "getZ" -> 0;
            case "getType" -> Material.NETHERITE_BLOCK;
            default -> null;
        });
        var tracker = new BlockMutationTracker(b -> true, b -> false);
        tracker.markPlaced(block);
        tracker.recordCustom(block, new CustomItem(16));
        assertEquals(15, brightness.get().getBlockLight());
        assertEquals(15, brightness.get().getSkyLight());
        var reward = (CustomItem) tracker.customDrop(block);
        assertEquals(1, reward.getAmount());
        reward.setAmount(6);
        assertEquals(1, tracker.customDrop(block).getAmount());
        assertTrue(tracker.mayBreak(block));
        assertFalse(tracker.mayMutate(block, BlockMutationTracker.MutationCause.PISTON));
        tracker.forget(block);
        assertNull(tracker.customDrop(block));
    }

    private static final class CustomItem extends ItemStack {
        private final PersistentDataContainerView tags = proxy(PersistentDataContainerView.class, (p, m, a) -> m.getName().equals("has"));
        private int amount;

        private CustomItem(int amount) {this.amount = amount;}
        @Override public PersistentDataContainerView getPersistentDataContainer() {return tags;}
        @Override public Material getType() {return Material.NETHERITE_BLOCK;}
        @Override public int getAmount() {return amount;}
        @Override public void setAmount(int amount) {this.amount = amount;}
        @Override public boolean hasItemMeta() {return true;}
        @Override public ItemMeta getItemMeta() {return proxy(ItemMeta.class, (p, m, a) -> m.getName().equals("hasItemModel"));}
        @Override public ItemStack clone() {return new CustomItem(amount);}
    }

}
