package gg.itzkatze.katze.luckyjump.world;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpProtectionTest {

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @Test
    void raceAllowsTakingAndDroppingButNotDepositing() {
        assertFalse(LuckyJumpProtectionListener.blocksRaceInventoryAction(true, "PICKUP_ALL"));
        assertFalse(LuckyJumpProtectionListener.blocksRaceInventoryAction(true, "MOVE_TO_OTHER_INVENTORY"));
        assertTrue(LuckyJumpProtectionListener.blocksRaceInventoryAction(true, "PLACE_ALL"));
        assertTrue(LuckyJumpProtectionListener.blocksRaceInventoryAction(true, "HOTBAR_SWAP"));
        assertTrue(LuckyJumpProtectionListener.blocksRaceInventoryAction(false, "MOVE_TO_OTHER_INVENTORY"));
        assertFalse(LuckyJumpProtectionListener.blocksRaceInventoryAction(false, "DROP_ONE_SLOT"));
        assertFalse(LuckyJumpProtectionListener.blocksRaceInventoryAction(false, "PICKUP_ALL"));
    }

    @Test
    void workstationInventoriesRemainUsableDuringTheRace() {
        assertFalse(LuckyJumpProtectionListener.restrictedRaceInventory("WORKBENCH"));
        assertFalse(LuckyJumpProtectionListener.restrictedRaceInventory("ANVIL"));
        assertFalse(LuckyJumpProtectionListener.restrictedRaceInventory("ENCHANTING"));
        assertTrue(LuckyJumpProtectionListener.restrictedRaceInventory("CHEST"));
    }

    @Test
    void participantsCannotPlaceBlocksDuringEitherPhase() {
        World arena = proxy(World.class, (p, m, a) -> null);
        Block block = proxy(Block.class, (p, m, a) -> m.getName().equals("getWorld") ? arena : null);
        var replaced = proxy(org.bukkit.block.BlockState.class, (p, m, a) -> Material.AIR);
        Player player = proxy(Player.class, (p, m, a) -> null);
        var tracker = new BlockMutationTracker(b -> true, b -> false);
        for (boolean race : new boolean[]{true, false}) {
            var guard = new LuckyJumpProtectionListener(tracker, w -> w == arena, p -> true,
                    () -> true, () -> race, b -> false, (p, b) -> false, (p, from, to) -> true);
            var event = new BlockPlaceEvent(block, replaced, block, null, player, true, org.bukkit.inventory.EquipmentSlot.HAND);
            guard.placeBlock(event);
            assertTrue(event.isCancelled());
        }
    }

    @Test
    void immutableAndSpecialCellsStayProtectedWhilePlacedCellsCanBreak() {
        UUID worldId = UUID.randomUUID();
        World world = proxy(World.class, (p, m, a) -> m.getName().equals("getUID") ? worldId : null);
        Block block = proxy(
                Block.class, (p, m, a) -> switch (m.getName()) {
                    case "getWorld" -> world;
                    case "getX", "getY", "getZ" -> 0;
                    case "isEmpty" -> false;
                    default -> null;
                }
        );
        BlockMutationTracker tracker = new BlockMutationTracker(b -> true, b -> false);
        assertFalse(tracker.mayMutate(block, BlockMutationTracker.MutationCause.EXPLOSION));
        assertFalse(tracker.mayMutate(block, BlockMutationTracker.MutationCause.PLACE));
        tracker.markPlaced(block);
        assertTrue(tracker.mayBreak(block));
        assertTrue(tracker.mayMutate(block, BlockMutationTracker.MutationCause.FIRE));
        BlockMutationTracker special = new BlockMutationTracker(b -> true, b -> true);
        assertFalse(special.mayMutate(block, BlockMutationTracker.MutationCause.PLACE));
        assertFalse(special.mayBreak(block));
    }

    @Test
    void fireCellsCanBeBrokenWhileTheRestOfTheCourseCannot() {
        World world = proxy(World.class, (p, m, a) -> m.getName().equals("getUID") ? UUID.randomUUID() : null);
        Block courseBlock = proxy(Block.class, (p, m, a) -> switch (m.getName()) {
            case "getWorld" -> world;
            case "getX", "getY", "getZ" -> 0;
            case "getType" -> Material.STONE;
            default -> null;
        });
        Block fire = proxy(Block.class, (p, m, a) -> switch (m.getName()) {
            case "getWorld" -> world;
            case "getX", "getY", "getZ" -> 0;
            case "getType" -> Material.FIRE;
            default -> null;
        });
        BlockMutationTracker tracker = new BlockMutationTracker(b -> true, b -> false);
        assertFalse(tracker.mayBreak(courseBlock));
        assertTrue(tracker.mayBreak(fire));
    }

}

