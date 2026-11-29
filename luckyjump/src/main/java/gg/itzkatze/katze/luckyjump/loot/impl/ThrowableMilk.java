package gg.itzkatze.katze.luckyjump.loot.impl;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ThrowableMilk implements Listener {
    private static final String ID = "throwable_milk";
    private static final double RADIUS = 4;
    private final Predicate<Player> allowed;
    private final Predicate<World> owned;
    private final Supplier<UUID> round;
    private final BiPredicate<UUID, Player> targetAllowed;

    public ThrowableMilk(Predicate<Player> allowed, Predicate<World> owned, Supplier<UUID> round, BiPredicate<UUID, Player> targetAllowed) {
        this.allowed = allowed;
        this.owned = owned;
        this.round = round;
        this.targetAllowed = targetAllowed;
    }

    public static ItemStack item() {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        meta.setColor(Color.WHITE);
        meta.customName(Component.translatable("katze.luckyjump.item.throwable_milk.name", NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.translatable("katze.luckyjump.item.throwable_milk.lore", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(ThrowingStars.STAR, PersistentDataType.STRING, ID);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void launch(PlayerLaunchProjectileEvent event) {
        if (!(event.getProjectile() instanceof ThrownPotion potion) || !owned.test(potion.getWorld())) return;
        if (!ID.equals(event.getItemStack().getPersistentDataContainer().get(ThrowingStars.STAR, PersistentDataType.STRING))) return;
        UUID roundId = round.get();
        Player player = event.getPlayer();
        if (roundId == null || !allowed.test(player)) {
            event.setCancelled(true);
            return;
        }
        PersistentDataContainer data = potion.getPersistentDataContainer();
        data.set(ThrowingStars.STAR, PersistentDataType.STRING, ID);
        data.set(ThrowingStars.ROUND, PersistentDataType.STRING, roundId.toString());
        data.set(ThrowingStars.OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void impact(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        if (!owned.test(projectile.getWorld())) return;
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        if (!ID.equals(data.get(ThrowingStars.STAR, PersistentDataType.STRING))) return;
        UUID currentRound = round.get();
        String owner = data.get(ThrowingStars.OWNER, PersistentDataType.STRING);
        if (currentRound == null || !currentRound.toString().equals(data.get(ThrowingStars.ROUND, PersistentDataType.STRING)) || owner == null) return;
        UUID shooter = UUID.fromString(owner);
        data.remove(ThrowingStars.STAR);
        Location impact = projectile.getLocation();
        World world = projectile.getWorld();
        world.spawnParticle(Particle.CLOUD, impact, 24, 0.6, 0.3, 0.6, 0.02);
        for (Entity entity : world.getNearbyEntities(impact, RADIUS, RADIUS, RADIUS)) {
            if (entity instanceof Player target && target.getLocation().distanceSquared(impact) <= RADIUS * RADIUS && targetAllowed.test(shooter, target)) {
                for (PotionEffect effect : List.copyOf(target.getActivePotionEffects())) target.removePotionEffect(effect.getType());
            }
        }
    }
}
