package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.KatzeGames;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

public final class PortableWorkstations implements Listener {
    private final Predicate<Player> allowed;
    private final Map<UUID, EnchantingInventory> enchanting = new HashMap<>();

    public PortableWorkstations(Predicate<Player> allowed) {this.allowed = allowed;}

    static boolean isWorkstation(Material material) {
        return material == Material.CRAFTING_TABLE || material == Material.ANVIL || material == Material.ENCHANTING_TABLE;
    }

    static boolean blocksLapisAction(int rawSlot, InventoryAction action, Material current) {
        return rawSlot == 1 || action == InventoryAction.COLLECT_TO_CURSOR
                || (rawSlot >= 2 && action == InventoryAction.MOVE_TO_OTHER_INVENTORY && current == Material.LAPIS_LAZULI);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.isCancelled() && event.getAction() != Action.RIGHT_CLICK_AIR) return;
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || !isWorkstation(item.getType()) || !allowed.test(player)) return;
        event.setCancelled(true);
        switch (item.getType()) {
            case CRAFTING_TABLE -> player.openWorkbench(null, true);
            case ANVIL -> player.openAnvil(null, true);
            case ENCHANTING_TABLE -> {
                InventoryView view = player.openEnchanting(null, true);
                if (view != null && view.getTopInventory() instanceof EnchantingInventory inventory) {
                    enchanting.put(player.getUniqueId(), inventory);
                    refill(inventory);
                }
            }
            default -> throw new IllegalStateException("Unexpected workstation");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !isPortable(player, event.getView())) return;
        ItemStack current = event.getCurrentItem();
        if (blocksLapisAction(event.getRawSlot(), event.getAction(), current == null ? null : current.getType())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && isPortable(player, event.getView()) && event.getRawSlots().contains(1)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void enchant(EnchantItemEvent event) {
        Player player = event.getEnchanter();
        if (!isPortable(player, event.getView())) return;
        EnchantingInventory inventory = enchanting.get(player.getUniqueId());
        Bukkit.getScheduler().runTask(KatzeGames.get(), () -> {
            if (player.isOnline() && isPortable(player, player.getOpenInventory())) refill(inventory);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void close(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !isPortable(player, event.getView())) return;
        enchanting.remove(player.getUniqueId()).setSecondary(null);
    }

    public void close() {
        for (Map.Entry<UUID, EnchantingInventory> entry : Map.copyOf(enchanting).entrySet()) {
            entry.getValue().setSecondary(null);
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && isPortable(player, player.getOpenInventory())) player.closeInventory();
        }
        enchanting.clear();
    }

    private boolean isPortable(Player player, InventoryView view) {
        return enchanting.get(player.getUniqueId()) != null && enchanting.get(player.getUniqueId()) == view.getTopInventory();
    }

    private static void refill(EnchantingInventory inventory) {inventory.setSecondary(new ItemStack(Material.LAPIS_LAZULI, 3));}
}
