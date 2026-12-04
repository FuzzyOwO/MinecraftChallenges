package gg.itzkatze.katze.luckyjump.loot.impl;
import org.junit.jupiter.api.Test;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.persistence.PersistentDataContainer;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ThrowingStarsTest {
    @Test
    void fireStarAffectsNearbyPlayersOnce() {
        UUID round = UUID.randomUUID(), shooter = UUID.randomUUID();
        Map<NamespacedKey, String> tags = new HashMap<>();
        tags.put(new NamespacedKey("katzegames", "luckyjump_star"), "fire");
        tags.put(new NamespacedKey("katzegames", "luckyjump_star_round"), round.toString());
        tags.put(new NamespacedKey("katzegames", "luckyjump_star_owner"), shooter.toString());
        PersistentDataContainer data = proxy(PersistentDataContainer.class, (object, method, arguments) -> switch (method.getName()) {
            case "get" -> tags.get(arguments[0]);
            case "remove" -> {tags.remove(arguments[0]); yield null;}
            default -> throw new AssertionError(method.getName());
        });
        AtomicInteger fireTicks = new AtomicInteger();
        World[] world = new World[1];
        Player target = proxy(Player.class, (object, method, arguments) -> switch (method.getName()) {
            case "getLocation" -> new Location(world[0], 1, 2, 3);
            case "getFireTicks" -> fireTicks.get();
            case "setFireTicks" -> {fireTicks.set((int) arguments[0]); yield null;}
            default -> throw new AssertionError(method.getName());
        });
        world[0] = proxy(World.class, (object, method, arguments) -> switch (method.getName()) {
            case "getNearbyEntities" -> List.of(target);
            case "equals" -> object == arguments[0];
            default -> throw new AssertionError(method.getName());
        });
        Snowball projectile = proxy(Snowball.class, (object, method, arguments) -> switch (method.getName()) {
            case "getWorld" -> world[0];
            case "getPersistentDataContainer" -> data;
            case "getLocation" -> new Location(world[0], 0, 2, 3);
            case "remove" -> null;
            default -> throw new AssertionError(method.getName());
        });
        ThrowingStars listener = new ThrowingStars(player -> true, candidate -> candidate == world[0], () -> round, (owner, player) -> owner.equals(shooter));
        listener.impact(new ProjectileHitEvent(projectile));
        assertEquals(100, fireTicks.get());
        fireTicks.set(0);
        listener.impact(new ProjectileHitEvent(projectile));
        assertEquals(0, fireTicks.get());
    }
    @Test
    void starsHaveThreeItemsAndShortAreaEffects() {
        assertEquals(3, ThrowingStars.DROP_AMOUNT);
        assertEquals(100, ThrowingStars.EFFECT_TICKS);
        assertTrue(ThrowingStars.withinRadius(16));
        assertFalse(ThrowingStars.withinRadius(16.01));
        assertEquals(ThrowingStars.Kind.ICE, ThrowingStars.kind("ice"));
        assertEquals(ThrowingStars.Kind.POISON, ThrowingStars.kind("poison"));
        assertEquals(ThrowingStars.Kind.FIRE, ThrowingStars.kind("fire"));
        assertNull(ThrowingStars.kind("unknown"));
    }

    @Test
    void excludesThrowerAndTeammates() {
        UUID shooter = UUID.randomUUID(), target = UUID.randomUUID();
        assertFalse(ThrowingStars.opposing(shooter, shooter, "one", "two"));
        assertFalse(ThrowingStars.opposing(shooter, target, "one", "one"));
        assertTrue(ThrowingStars.opposing(shooter, target, "one", "two"));
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
