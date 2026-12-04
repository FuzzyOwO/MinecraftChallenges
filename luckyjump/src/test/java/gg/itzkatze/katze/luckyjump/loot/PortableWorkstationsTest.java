package gg.itzkatze.katze.luckyjump.loot;

import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PortableWorkstationsTest {
    @Test
    void onlyWorkstationItemsOpenPortableMenus() {
        assertTrue(PortableWorkstations.isWorkstation(Material.CRAFTING_TABLE));
        assertTrue(PortableWorkstations.isWorkstation(Material.ANVIL));
        assertTrue(PortableWorkstations.isWorkstation(Material.ENCHANTING_TABLE));
        assertFalse(PortableWorkstations.isWorkstation(Material.STONE));
    }

    @Test
    void suppliedLapisCannotBeTakenOrMixedWithPlayerLapis() {
        assertTrue(PortableWorkstations.blocksLapisAction(1, InventoryAction.PICKUP_ALL, null));
        assertTrue(PortableWorkstations.blocksLapisAction(5, InventoryAction.COLLECT_TO_CURSOR, null));
        assertTrue(PortableWorkstations.blocksLapisAction(5, InventoryAction.MOVE_TO_OTHER_INVENTORY, Material.LAPIS_LAZULI));
        assertFalse(PortableWorkstations.blocksLapisAction(0, InventoryAction.PLACE_ALL, Material.DIAMOND_SWORD));
        assertFalse(PortableWorkstations.blocksLapisAction(5, InventoryAction.MOVE_TO_OTHER_INVENTORY, Material.DIAMOND_SWORD));
    }
}
