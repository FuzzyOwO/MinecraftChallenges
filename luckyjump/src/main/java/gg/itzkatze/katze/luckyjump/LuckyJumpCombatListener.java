package gg.itzkatze.katze.luckyjump;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class LuckyJumpCombatListener implements Listener {

    private final Hooks hooks;
    private final Map<UUID, UUID> pendingDeaths = new HashMap<>();

    public LuckyJumpCombatListener(Hooks hooks) {this.hooks = Objects.requireNonNull(hooks);}

    static boolean attackAllowed(boolean running, boolean holding) {return running && !holding;}

    private static Player playerSource(Entity source) {
        if (source instanceof Player player) return player;
        if (source instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) return player;
        }
        return null;
    }

    public void clear() {pendingDeaths.clear();}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !hooks.combatant(victim)) return;
        if (!hooks.running() || hooks.protectedFromDamage(victim)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void attack(EntityDamageByEntityEvent event) {
        Player attacker = playerSource(event.getDamager());
        if (attacker == null || !hooks.combatant(attacker)) return;
        if (!attackAllowed(hooks.running(), hooks.holding(attacker))) {
            event.setCancelled(true);
            return;
        }
        hooks.attacked(attacker);
        if (event.getEntity() instanceof Player victim && hooks.combatant(victim)
                && ((!attacker.getUniqueId().equals(victim.getUniqueId()) && hooks.sameSide(attacker, victim))
                || hooks.protectedFromDamage(victim))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!hooks.combatant(player)) return;
        UUID incident = pendingDeaths.computeIfAbsent(player.getUniqueId(), ignored -> UUID.randomUUID());
        boolean retain = hooks.death(player, incident);
        event.setKeepInventory(retain);
        event.setKeepLevel(retain);
        event.getDrops().clear();
        event.setDroppedExp(0);
        event.deathMessage(null);
        LuckyJumpDeath.announceAndRespawn(player, true, hooks.match());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void respawn(PlayerRespawnEvent event) {
        UUID incident = pendingDeaths.remove(event.getPlayer().getUniqueId());
        if (incident != null) hooks.respawn(event, incident);
    }

    public interface Hooks {

        default LuckyJumpMatch match() {return null;}

        boolean combatant(Player player);

        boolean running();

        boolean protectedFromDamage(Player player);

        default boolean holding(Player player) {return false;}

        boolean sameSide(Player attacker, Player victim);

        void attacked(Player attacker);

        boolean death(Player player, UUID incidentId);

        void respawn(PlayerRespawnEvent event, UUID incidentId);

    }

}

