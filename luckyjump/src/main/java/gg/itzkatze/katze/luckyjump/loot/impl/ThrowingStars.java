package gg.itzkatze.katze.luckyjump.loot.impl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.UUID;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ThrowingStars implements Listener {
    static final int DROP_AMOUNT = 3;
    static final int EFFECT_TICKS = 100;
    private static final double RADIUS = 4;
    static final NamespacedKey STAR = new NamespacedKey("katzegames", "luckyjump_star");
    static final NamespacedKey ROUND = new NamespacedKey("katzegames", "luckyjump_star_round");
    static final NamespacedKey OWNER = new NamespacedKey("katzegames", "luckyjump_star_owner");
    private final Predicate<Player> allowed;
    private final Predicate<World> owned;
    private final Supplier<UUID> round;
    private final BiPredicate<UUID, Player> targetAllowed;

    public ThrowingStars(Predicate<Player> allowed, Predicate<World> owned, Supplier<UUID> round, BiPredicate<UUID, Player> targetAllowed) {
        this.allowed = allowed;
        this.owned = owned;
        this.round = round;
        this.targetAllowed = targetAllowed;
    }

    public enum Kind {
        ICE("ice", "ice_star", Material.PINK_DYE, NamedTextColor.AQUA),
        POISON("poison", "poison_star", Material.ORANGE_DYE, NamedTextColor.GREEN),
        FIRE("fire", "fire_star", Material.MAGENTA_DYE, NamedTextColor.RED),
        SMOKE_GRENADE("smoke_grenade", "smoke_grenade", Material.FIREWORK_STAR, NamedTextColor.YELLOW);

        final String id;
        final String itemKey;
        final Material icon;
        final NamedTextColor color;
        Kind(String id, String itemKey, Material icon, NamedTextColor color) {
            this.id = id;
            this.itemKey = itemKey;
            this.icon = icon;
            this.color = color;
        }
    }

    static Kind kind(String id) {
        if (id != null) for (Kind kind : Kind.values()) if (kind.id.equals(id)) return kind;
        return null;
    }

    static boolean withinRadius(double distanceSquared) {return distanceSquared <= RADIUS * RADIUS;}

    public static boolean opposing(UUID shooter, UUID target, String shooterSide, String targetSide) {
        return !shooter.equals(target) && !shooterSide.equals(targetSide);
    }

    public static ItemStack item(Kind kind) {
        boolean smoke = kind == Kind.SMOKE_GRENADE;
        ItemStack item = new ItemStack(kind.icon, DROP_AMOUNT);
        ItemMeta meta = item.getItemMeta();
        String key = "katze.luckyjump.item." + kind.itemKey;
        meta.customName(Component.translatable(key + ".name", kind.color).decoration(TextDecoration.ITALIC, false));
        NamedTextColor loreColor = smoke ? NamedTextColor.GREEN : kind.color;
        meta.lore(List.of(Component.translatable(key + ".lore", loreColor)
                .decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(STAR, PersistentDataType.STRING, kind.id);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void throwStar(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.isCancelled() && event.getAction() != Action.RIGHT_CLICK_AIR) return;
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta() || event.getHand() == null) return;
        Kind kind = kind(item.getItemMeta().getPersistentDataContainer().get(STAR, PersistentDataType.STRING));
        if (kind == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        UUID roundId = round.get();
        if (roundId == null || !allowed.test(player)) return;
        Snowball projectile = player.launchProjectile(Snowball.class);
        ItemStack visual = item.clone();
        visual.setAmount(1);
        projectile.setItem(visual);
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        data.set(STAR, PersistentDataType.STRING, kind.id);
        data.set(ROUND, PersistentDataType.STRING, roundId.toString());
        data.set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
        if (item.getAmount() <= 1) player.getInventory().setItem(event.getHand(), null);
        else item.setAmount(item.getAmount() - 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void impact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball projectile) || !owned.test(projectile.getWorld())) return;
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        Kind kind = kind(data.get(STAR, PersistentDataType.STRING));
        String savedRound = data.get(ROUND, PersistentDataType.STRING);
        String savedOwner = data.get(OWNER, PersistentDataType.STRING);
        UUID current = round.get();
        if (kind == null || current == null || !current.toString().equals(savedRound) || savedOwner == null) return;
        UUID shooter;
        try {shooter = UUID.fromString(savedOwner);} catch (IllegalArgumentException exception) {return;}
        data.remove(STAR);
        Location impact = projectile.getLocation();
        projectile.remove();
        if (kind == Kind.SMOKE_GRENADE) {
            impact.getWorld().spawnParticle(Particle.SMOKE, impact, 40, 1, 0.5, 1, 0.02);
        }
        for (Entity entity : impact.getWorld().getNearbyEntities(impact, RADIUS, RADIUS, RADIUS)) {
            if (!(entity instanceof Player player) || !withinRadius(player.getLocation().distanceSquared(impact)) || !targetAllowed.test(shooter, player)) continue;
            switch (kind) {
                case ICE -> player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, EFFECT_TICKS, 1));
                case POISON -> player.addPotionEffect(new PotionEffect(PotionEffectType.POISON, EFFECT_TICKS, 0));
                case FIRE -> player.setFireTicks(Math.max(player.getFireTicks(), EFFECT_TICKS));
                case SMOKE_GRENADE -> player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, EFFECT_TICKS, 0));
            }
        }
    }
}
