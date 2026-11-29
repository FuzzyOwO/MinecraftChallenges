package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.arena.ArenaCatalog;
import gg.itzkatze.katze.luckyjump.arena.ArenaDefinition;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathLootPlacementTest {

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private static World world(Set<DeathLootPlacement.BlockPosition> occupied, int floorY) {
        return proxy(
                World.class, (p, method, args) -> {
                    if (!method.getName().equals("getBlockAt")) return null;
                    int x = (int) args[0], y = (int) args[1], z = (int) args[2];
                    boolean floor = y == floorY;
                    boolean blocked = floor || occupied.contains(new DeathLootPlacement.BlockPosition(x, y, z));
                    return proxy(
                            Block.class, (bp, bm, ba) -> switch (bm.getName()) {
                                case "isEmpty", "isPassable" -> !blocked;
                                case "isLiquid" -> false;
                                case "getType" -> blocked ? Material.STONE : Material.AIR;
                                default -> null;
                            }
                    );
                }
        );
    }

    @Test
    void usesNearestFreeCellAndReservesSimultaneousDeaths() throws Exception {
        ArenaDefinition arena = ArenaCatalog.development();
        Set<DeathLootPlacement.BlockPosition> occupied = new HashSet<>();
        World world = world(occupied, arena.origin().y());
        Location death = new Location(world, 8.5, 65, 8.5);
        DeathLootPlacement.BlockPosition first = DeathLootPlacement.find(death, arena, Set.of()).orElseThrow();
        assertEquals(new DeathLootPlacement.BlockPosition(8, 65, 8), first);
        assertEquals(new DeathLootPlacement.BlockPosition(7, 65, 8), DeathLootPlacement.find(death, arena, Set.of(first)).orElseThrow());
        occupied.add(first);
        assertEquals(new DeathLootPlacement.BlockPosition(7, 65, 8), DeathLootPlacement.find(death, arena, Set.of()).orElseThrow());
    }

    @Test
    void voidUsesFallbackAndFullArenaReturnsEmpty() throws Exception {
        ArenaDefinition arena = ArenaCatalog.development();
        Set<DeathLootPlacement.BlockPosition> occupied = new HashSet<>();
        World world = world(occupied, arena.origin().y());
        assertEquals(
                new DeathLootPlacement.BlockPosition(8, 65, 8),
                DeathLootPlacement.find(new Location(world, 500, -40, 500), arena, Set.of()).orElseThrow()
        );
        for (int x = 0; x < 17; x++) for (int z = 0; z < 17; z++) for (int y = 65; y <= 66; y++) occupied.add(new DeathLootPlacement.BlockPosition(x, y, z));
        assertTrue(DeathLootPlacement.find(new Location(world, 8, 65, 8), arena, Set.of()).isEmpty());
    }

}
