package gg.itzkatze.katze.luckyjump;

import com.google.gson.JsonObject;
import gg.itzkatze.katze.luckyjump.loot.DeathLootStore;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrop;
import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrops;
import gg.itzkatze.katze.luckyjump.loot.RandomLuckyBlocks;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpLootSnapshotTest {

    @Test
    void correspondingBlocksUseTheSameArchiveWithIndependentRewardRolls() {
        var rewards = new ArrayList<String>();
        var a = new LuckyDrops(List.of(reward("A.1", rewards), reward("A.2", rewards)));
        var b = new LuckyDrops(List.of(reward("B.1", rewards), reward("B.2", rewards)));
        var variants = new RandomLuckyBlocks(List.of(new RandomLuckyBlocks.Variant("A.zip", a, null),
                new RandomLuckyBlocks.Variant("B.zip", b, null)));
        var tracker = tracker();
        UUID worldId = UUID.randomUUID();
        World world = proxy(World.class, (proxy, method, args) -> method.getName().equals("getUID") ? worldId : null);
        Player player = proxy(Player.class, (proxy, method, args) -> null);
        var blocks = new LuckyBlockService(UUID.randomUUID(), a, new DeathLootStore(), tracker, new Random(5),
                (id, failure) -> {throw failure;}, (ticks, task) -> task.run(), variants,
                p -> new BlockMutationTracker.Position(new UUID(0, 0), 0, p.y(), p.z()));
        Block leftFirst = sponge(world, 0, 1);
        Block rightFirst = sponge(world, 40, 1);
        Block leftSecond = sponge(world, 0, 2);
        Block rightSecond = sponge(world, 40, 2);
        for (Block block : List.of(leftFirst, rightFirst, leftSecond, rightSecond)) blocks.registerOriginal(block);
        for (Block block : List.of(leftFirst, leftSecond, rightSecond, rightFirst)) assertTrue(blocks.open(player, block));
        assertEquals(4, rewards.size());
        assertEquals(rewards.get(0).charAt(0), rewards.get(3).charAt(0));
        assertEquals(rewards.get(1).charAt(0), rewards.get(2).charAt(0));
        var expected = new Random(5);
        for (String reward : rewards) {
            int selected = expected.nextInt(2) + 1;
            assertEquals(reward.charAt(0) + "." + selected + ":" + expected.nextLong(), reward);
        }
    }

    private static LuckyDrop reward(String id, List<String> rewards) {
        return new LuckyDrop() {
            public String id() {return id;}
            public void apply(LuckyDropContext context) {rewards.add(id + ":" + context.random().nextLong());}
        };
    }

    private static Block sponge(World world, int x, int z) {
        return proxy(Block.class, (proxy, method, args) -> switch (method.getName()) {
            case "getWorld" -> world;
            case "getX" -> x;
            case "getY" -> 80;
            case "getZ" -> z;
            case "getType" -> Material.SPONGE;
            case "getLocation" -> new Location(world, x, 80, z);
            default -> null;
        });
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static BlockMutationTracker tracker() {return new BlockMutationTracker(block -> true, block -> false);}

    private static LuckyBlockService blocks(BlockMutationTracker tracker, DeathLootStore store) {
        return new LuckyBlockService(
                UUID.randomUUID(), new LuckyDrops(List.of(new LuckyDrop() {
            public String id() {return "test";}

            public void apply(LuckyDropContext context) {}
        })), store, tracker, new Random(1), (id, exception) -> {}
        );
    }

    @Test
    void roundtripRetainsOwnershipItemsAndDoesNotReplay() {
        BlockMutationTracker originalTracker = tracker();
        DeathLootStore originalStore = new DeathLootStore();
        LuckyBlockService originalBlocks = blocks(originalTracker, originalStore);
        BlockMutationTracker.Position mutable = new BlockMutationTracker.Position(UUID.randomUUID(), 1, 2, 3);
        BlockMutationTracker.Position sponge = new BlockMutationTracker.Position(mutable.worldId(), 4, 5, 6);
        originalTracker.restore(Set.of(mutable));
        originalBlocks.registerOriginal(sponge);
        UUID incident = UUID.randomUUID();
        UUID id = originalStore.create(incident, Arrays.asList(new Item(7), null, new Item(0)));
        JsonObject data = LuckyJumpLootSnapshot.capture(
                originalTracker, originalBlocks, originalStore, item -> {
                    if (item.isEmpty()) throw new IllegalArgumentException("Empty item cannot be serialized");
                    return new byte[]{(byte) ((Item) item).value};
                }
        );
        BlockMutationTracker targetTracker = tracker();
        DeathLootStore targetStore = new DeathLootStore();
        LuckyBlockService targetBlocks = blocks(targetTracker, targetStore);
        LuckyJumpLootSnapshot.restore(data, targetTracker, targetBlocks, targetStore, bytes -> new Item(bytes[0]));
        assertEquals(Set.of(mutable), targetTracker.snapshot());
        assertTrue(targetBlocks.isProtected(sponge));
        List<ItemStack> recovered = targetStore.consume(id).orElseThrow();
        assertEquals(7, ((Item) recovered.get(0)).value);
        assertNull(recovered.get(1));
        assertNull(recovered.get(2));
        assertEquals(id, targetStore.create(incident, List.of(new Item(99))));
        assertTrue(targetStore.consume(id).isEmpty());
        assertThrows(IllegalStateException.class, () -> LuckyJumpLootSnapshot.restore(data, targetTracker, targetBlocks, targetStore, bytes -> new Item(bytes[0])));
    }

    private static final class Item extends ItemStack {

        final int value;

        Item(int value) {this.value = value;}

        @Override
        public boolean isEmpty() {return value == 0;}

        @Override
        public Item clone() {return new Item(value);}

    }

}

