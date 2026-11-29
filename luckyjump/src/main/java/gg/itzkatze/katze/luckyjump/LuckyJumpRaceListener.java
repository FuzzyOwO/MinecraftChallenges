package gg.itzkatze.katze.luckyjump;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class LuckyJumpRaceListener implements Listener {

    private final Hooks hooks;
    private final Map<UUID, UUID> pendingFailures = new HashMap<>();
    private final LuckyJumpPlateTracker plates = new LuckyJumpPlateTracker();

    public LuckyJumpRaceListener(Hooks hooks) {this.hooks = Objects.requireNonNull(hooks);}

    public void completeFailure(UUID playerId, UUID incidentId) {pendingFailures.remove(playerId, incidentId);}

    public void clear() {
        pendingFailures.clear();
        plates.clear();
    }

    public Map<UUID, UUID> snapshotFailures() {return Map.copyOf(pendingFailures);}

    public void restoreFailures(Map<UUID, UUID> saved) {
        pendingFailures.clear();
        pendingFailures.putAll(saved);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void movement(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (event.getTo() == null || !hooks.racing(player) || !hooks.running()) {
            plates.leave(player.getUniqueId());
            return;
        }
        Block block = event.getTo().getBlock();
        Material material = block.getType();
        if (material == Material.LIGHT_WEIGHTED_PRESSURE_PLATE || material == Material.HEAVY_WEIGHTED_PRESSURE_PLATE) {
            if (plates.enter(player.getUniqueId(), block.getWorld().getUID().toString(), block.getX(), block.getY(), block.getZ())) hooks.plate(player, block);
        } else plates.leave(player.getUniqueId());
        if (!hooks.outside(player, event.getTo())) return;
        event.setCancelled(true);
        UUID id = player.getUniqueId();
        if (pendingFailures.containsKey(id)) return;
        UUID incident = UUID.randomUUID();
        pendingFailures.put(id, incident);
        hooks.failure(player, incident, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hooks.racing(player)) return;
        var source = event.getDamageSource();
        var direct = source.getDirectEntity();
        Location origin = direct == null ? source.getSourceLocation() : origin(direct);
        if (hooks.finished(player) || !hooks.running() || hooks.crossesLane(player, origin)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void knockback(EntityKnockbackEvent event) {
        if (event instanceof EntityPushedByEntityAttackEvent attack && event.getEntity() instanceof Player player && hooks.racing(player)
                && hooks.crossesLane(player, origin(attack.getPushedBy()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void splash(PotionSplashEvent event) {
        Location origin = origin(event.getPotion());
        for (var target : event.getAffectedEntities()) {
            if (target instanceof Player player && hooks.racing(player) && hooks.crossesLane(player, origin)) event.setIntensity(player, 0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void cloud(AreaEffectCloudApplyEvent event) {
        var cloud = event.getEntity();
        Location origin = cloud.getSource() instanceof Entity source ? source.getLocation() : cloud.getLocation();
        event.getAffectedEntities().removeIf(target -> target instanceof Player player && hooks.racing(player) && hooks.crossesLane(player, origin));
    }

    private static Location origin(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) return shooter.getLocation();
        if (entity instanceof TNTPrimed tnt && tnt.getSource() != null) return tnt.getSource().getLocation();
        return entity.getLocation();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void food(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && hooks.racing(player)) {
            event.setCancelled(true);
            player.setFoodLevel(20);
            player.setSaturation(20);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void exhaustion(EntityExhaustionEvent event) {
        if (event.getEntity() instanceof Player player && hooks.racing(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!hooks.racing(player)) return;
        UUID incident = pendingFailures.computeIfAbsent(player.getUniqueId(), ignored -> UUID.randomUUID());
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.getDrops().clear();
        event.setDroppedExp(0);
        event.deathMessage(null);
        hooks.failure(player, incident, true);
        LuckyJumpDeath.announceAndRespawn(player, false, hooks.match());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void respawn(PlayerRespawnEvent event) {
        UUID incident = pendingFailures.remove(event.getPlayer().getUniqueId());
        if (incident != null) hooks.respawn(event, incident);
    }

    public interface Hooks {

        default LuckyJumpMatch match() {return null;}

        boolean racing(Player player);

        default boolean finished(Player player) {return false;}
        default boolean crossesLane(Player player, Location origin) {return false;}

        boolean running();

        boolean outside(Player player, org.bukkit.Location destination);

        void plate(Player player, Block block);

        void failure(Player player, UUID incidentId, boolean death);

        void respawn(PlayerRespawnEvent event, UUID incidentId);

    }

}

