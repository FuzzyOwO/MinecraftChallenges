package gg.itzkatze.katze.text;

import gg.itzkatze.katze.KatzeGames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLocaleChangeEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class ItemLanguageListener implements Listener {
    private final Set<UUID> pending = new HashSet<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) schedule(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void language(PlayerLocaleChangeEvent event) {schedule(event.getPlayer());}
    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) {schedule(event.getPlayer());}
    @EventHandler(priority = EventPriority.MONITOR)
    public void respawn(PlayerRespawnEvent event) {schedule(event.getPlayer());}
    @EventHandler(priority = EventPriority.MONITOR)
    public void world(PlayerChangedWorldEvent event) {schedule(event.getPlayer());}
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {if (event.getWhoClicked() instanceof Player player) schedule(player);}
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {if (event.getWhoClicked() instanceof Player player) schedule(player);}
    @EventHandler(priority = EventPriority.MONITOR)
    public void close(InventoryCloseEvent event) {if (event.getPlayer() instanceof Player player) schedule(player);}

    private void schedule(Player player) {
        UUID id = player.getUniqueId();
        if (!pending.add(id)) return;
        Bukkit.getScheduler().runTask(KatzeGames.get(), () -> {
            pending.remove(id);
            if (!player.isOnline()) return;
            refresh(player.getInventory(), player);
            ItemStack cursor = player.getItemOnCursor();
            ItemStack translated = ItemTranslations.localize(cursor, player);
            if (translated != cursor) player.setItemOnCursor(translated);
        });
    }

    private void refresh(Inventory inventory, Player player) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            ItemStack translated = ItemTranslations.localize(item, player);
            if (translated != item) inventory.setItem(slot, translated);
        }
    }
}
