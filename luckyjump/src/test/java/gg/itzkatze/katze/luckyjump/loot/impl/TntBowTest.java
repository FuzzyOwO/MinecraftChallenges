package gg.itzkatze.katze.luckyjump.loot.impl;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TntBowTest {
    @Test
    void protectsOthersDuringJumpButAllowsSelfDamageAndBattleDamage() {
        UUID shooter = UUID.randomUUID(), target = UUID.randomUUID();
        assertTrue(TntBow.protectOtherPlayer(true, shooter, target));
        assertFalse(TntBow.protectOtherPlayer(true, shooter, shooter));
        assertFalse(TntBow.protectOtherPlayer(false, shooter, target));
    }
    @Test
    void identifiesMarkedArrowDamageForJumpPhaseProtection() {
        PersistentDataContainer data = proxy(PersistentDataContainer.class, (object, method, arguments) ->
                method.getName().equals("has") && arguments[0].equals(new NamespacedKey("katzegames", "luckyjump_tnt_arrow")));
        Projectile arrow = proxy(Projectile.class, (object, method, arguments) -> switch (method.getName()) {
            case "getPersistentDataContainer" -> data;
            default -> null;
        });
        assertTrue(TntBow.isTntProjectile(arrow));
        assertFalse(TntBow.isTntProjectile(null));
    }
    @Test
    void persistedCounterBreaksBowOnThirdShot() {
        AtomicInteger used = new AtomicInteger();
        PersistentDataContainer data = proxy(PersistentDataContainer.class, (object, method, arguments) -> switch (method.getName()) {
            case "getOrDefault" -> used.get();
            case "set" -> {used.set((int) arguments[2]); yield null;}
            default -> throw new AssertionError(method.getName());
        });
        assertFalse(TntBow.useShot(data));
        assertEquals(1, used.get());
        assertFalse(TntBow.useShot(data));
        assertEquals(2, used.get());
        assertTrue(TntBow.useShot(data));
        assertEquals(128, TntBow.shotDamage(384, 1));
        assertEquals(256, TntBow.shotDamage(384, 2));
    }

    @Test
    void markedProjectileExplodesOnlyOnceOnImpact() {
        AtomicBoolean marked = new AtomicBoolean(true);
        AtomicBoolean removed = new AtomicBoolean();
        AtomicInteger explosions = new AtomicInteger();
        PersistentDataContainer data = proxy(PersistentDataContainer.class, (object, method, arguments) -> switch (method.getName()) {
            case "has" -> marked.get() && arguments[0].equals(new NamespacedKey("katzegames", "luckyjump_tnt_arrow"));
            case "remove" -> {marked.set(false); yield null;}
            default -> throw new AssertionError(method.getName());
        });
        World world = proxy(World.class, (object, method, arguments) -> {
            if (method.getName().equals("createExplosion")) {
                assertEquals(TntBow.BLAST_POWER, arguments[2]);
                assertEquals(false, arguments[5]);
                explosions.incrementAndGet();
                return true;
            }
            throw new AssertionError(method.getName());
        });
        Projectile projectile = proxy(Projectile.class, (object, method, arguments) -> switch (method.getName()) {
            case "getWorld" -> world;
            case "getPersistentDataContainer" -> data;
            case "getShooter" -> null;
            case "getLocation" -> new Location(world, 1, 2, 3);
            case "remove" -> {removed.set(true); yield null;}
            default -> throw new AssertionError(method.getName());
        });
        TntBow listener = new TntBow(player -> true, candidate -> candidate == world, player -> false);
        listener.hit(new ProjectileHitEvent(projectile));
        listener.hit(new ProjectileHitEvent(projectile));
        assertTrue(removed.get());
        assertEquals(1, explosions.get());
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
