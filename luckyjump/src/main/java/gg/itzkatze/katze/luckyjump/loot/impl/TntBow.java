package gg.itzkatze.katze.luckyjump.loot.impl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import gg.itzkatze.katze.text.Texts;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.projectiles.ProjectileSource;

import java.util.function.Predicate;
import java.util.List;
import java.util.UUID;

public final class TntBow implements Listener {
    private static final NamespacedKey BOW = new NamespacedKey("katzegames", "luckyjump_tnt_bow_uses");
    private static final NamespacedKey ARROW = new NamespacedKey("katzegames", "luckyjump_tnt_arrow");
    private static final int MAX_USES = 3;
    static final float BLAST_POWER = 0.9f;
    private final Predicate<Player> allowed;
    private final Predicate<World> owned;
    private final Predicate<Player> protectFromOthers;
    private Player explosionShooter;
    private boolean exploding;

    public TntBow(Predicate<Player> allowed, Predicate<World> owned, Predicate<Player> protectFromOthers) {
        this.allowed = allowed;
        this.owned = owned;
        this.protectFromOthers = protectFromOthers;
    }

    static int remainingUses(int used) {return Math.max(0, MAX_USES - used);}

    static boolean protectOtherPlayer(boolean racing, UUID shooter, UUID victim) {
        return racing && (shooter == null || !shooter.equals(victim));
    }

    static boolean isTntProjectile(Entity entity) {
        return entity instanceof Projectile arrow && arrow.getPersistentDataContainer().has(ARROW, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void preventRaceDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player shooter;
        if (exploding && (event.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                || event.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION)) {
            shooter = explosionShooter;
        } else if (event instanceof EntityDamageByEntityEvent damage && isTntProjectile(damage.getDamager())) {
            ProjectileSource source = ((Projectile) damage.getDamager()).getShooter();
            shooter = source instanceof Player player ? player : null;
        } else return;
        if (protectOtherPlayer(protectFromOthers.test(victim), shooter == null ? null : shooter.getUniqueId(), victim.getUniqueId()))
            event.setCancelled(true);
    }

    static int shotDamage(int maxDamage, int used) {return maxDamage * used / MAX_USES;}

    static boolean useShot(PersistentDataContainer data) {
        int used = data.getOrDefault(BOW, PersistentDataType.INTEGER, 0) + 1;
        if (remainingUses(used) == 0) return true;
        data.set(BOW, PersistentDataType.INTEGER, used);
        return false;
    }

    public static ItemStack bow() {
        ItemStack item = new ItemStack(Material.BOW);
        ItemMeta meta = item.getItemMeta();
        meta.customName(Component.translatable("katze.luckyjump.item.tnt_bow.name", NamedTextColor.RED, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.translatable("katze.luckyjump.item.tnt_bow.lore", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(BOW, PersistentDataType.INTEGER, 0);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack arrows() {
        ItemStack item = new ItemStack(Material.ARROW, MAX_USES);
        ItemMeta meta = item.getItemMeta();
        meta.customName(Component.translatable("katze.luckyjump.item.tnt_arrow.name", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(ARROW, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private static boolean marked(ItemStack item, NamespacedKey key, PersistentDataType<?, ?> type) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(key, type);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void requireTntArrow(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !allowed.test(player)) return;
        if (marked(event.getBow(), BOW, PersistentDataType.INTEGER) && !marked(event.getConsumable(), ARROW, PersistentDataType.BYTE)) {
            event.setCancelled(true);
            player.sendMessage(Texts.render(Component.translatable("katze.luckyjump.item.tnt_bow.needs_arrows").color(NamedTextColor.RED), player));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void durability(PlayerItemDamageEvent event) {
        if (marked(event.getItem(), BOW, PersistentDataType.INTEGER)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !allowed.test(player)
                || !marked(event.getConsumable(), ARROW, PersistentDataType.BYTE) || !(event.getProjectile() instanceof AbstractArrow arrow)) return;
        arrow.getPersistentDataContainer().set(ARROW, PersistentDataType.BYTE, (byte) 1);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        if (!marked(event.getBow(), BOW, PersistentDataType.INTEGER)) return;
        EquipmentSlot hand = event.getHand();
        ItemStack held = player.getInventory().getItem(hand);
        if (!marked(held, BOW, PersistentDataType.INTEGER)) return;
        ItemMeta meta = held.getItemMeta();
        if (useShot(meta.getPersistentDataContainer())) {
            player.getInventory().setItem(hand, null);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1, 1);
        } else {
            Damageable durability = (Damageable) meta;
            int maximum = durability.hasMaxDamage() ? durability.getMaxDamage() : held.getType().getMaxDurability();
            int used = durability.getPersistentDataContainer().getOrDefault(BOW, PersistentDataType.INTEGER, 0);
            durability.setDamage(shotDamage(maximum, used));
            held.setItemMeta(meta);
            player.getInventory().setItem(hand, held);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hit(ProjectileHitEvent event) {
        Projectile arrow = event.getEntity();
        if (!owned.test(arrow.getWorld()) || !arrow.getPersistentDataContainer().has(ARROW, PersistentDataType.BYTE)) return;
        event.setCancelled(true);
        arrow.getPersistentDataContainer().remove(ARROW);
        ProjectileSource shooter = arrow.getShooter();
        Entity source = shooter instanceof Entity entity ? entity : arrow;
        org.bukkit.Location location = arrow.getLocation();
        arrow.remove();
        boolean previous = exploding;
        Player previousShooter = explosionShooter;
        exploding = true;
        explosionShooter = shooter instanceof Player player ? player : null;
        try {location.getWorld().createExplosion(source, location, BLAST_POWER, false, true, false);}
        finally {exploding = previous; explosionShooter = previousShooter;}
    }
}
