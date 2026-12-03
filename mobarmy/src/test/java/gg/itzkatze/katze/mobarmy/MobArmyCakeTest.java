package gg.itzkatze.katze.mobarmy;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MobArmyCakeTest {

    @Test void fightingPlayersCanEatCakesAndTheirArenaKeepsTheOriginalBlock() {
        for (Material cake : new Material[]{Material.CAKE, Material.CANDLE_CAKE}) {
            var fixture = new Fixture();
            var bite = fixture.eat(fixture.player, cake, 10, 90);
            fixture.listener.change(bite);
            assertFalse(bite.isCancelled(), cake.name());
            assertEquals(1, fixture.side.blocks.size(), cake.name());
            assertEquals("minecraft:" + cake.name().toLowerCase(Locale.ROOT), fixture.side.blocks.getFirst().original());
            assertFalse(fixture.side.blocks.getFirst().placed());
        }
    }

    @Test void cakeEatingStaysAllowedWhileCollectingAndOutsideCombat() {
        for (MobArmyMatch.Phase phase : new MobArmyMatch.Phase[]{MobArmyMatch.Phase.COLLECTION, MobArmyMatch.Phase.CONFIGURATION}) {
            var fixture = new Fixture();
            fixture.game.match.phase = phase;
            var bite = fixture.eat(fixture.player, Material.CAKE, 10, 90);
            fixture.listener.change(bite);
            assertFalse(bite.isCancelled(), phase.name());
            assertTrue(fixture.side.blocks.isEmpty(), phase.name());
        }
    }

    @Test void playersWaitingOnTheRoofAndSpectatorsCannotEatArenaCakes() {
        var resting = new Fixture();
        resting.side.roofTicks.put(resting.id, 100L);
        var waiting = new Fixture();
        waiting.side.preparing = true;
        var defeated = new Fixture();
        defeated.side.finished = true;
        var stranger = new Fixture();
        stranger.side.members.clear();

        for (var fixture : new Fixture[]{resting, waiting, defeated, stranger}) {
            var bite = fixture.eat(fixture.player, Material.CAKE, 10, 90);
            fixture.listener.change(bite);
            assertTrue(bite.isCancelled());
            assertTrue(fixture.side.blocks.isEmpty());
        }
    }

    @Test void mobsAndOtherBlockChangesStayBlockedDuringCombat() {
        var fixtures = new Fixture[]{new Fixture(), new Fixture()};
        for (var fixture : fixtures) {
            var stolen = fixture.eat(fixture.mob, Material.CAKE, 10, 90);
            var shoved = fixture.eat(fixture.player, Material.DIRT, 10, 90);
            fixture.listener.change(stolen);
            fixture.listener.change(shoved);
            assertTrue(stolen.isCancelled());
            assertTrue(shoved.isCancelled());
            assertTrue(fixture.side.blocks.isEmpty());
        }
    }

    private static final class Fixture {
        private final UUID id = UUID.randomUUID();
        private final MobArmyGame game = new MobArmy().game;
        private final MobArmyMatch.Side side = new MobArmyMatch.Side();
        private final MobArmyListener listener = new MobArmyListener(game);
        private final World world = proxy(World.class, Map.of("getKey", MobArmyArena.worldKey(0)));
        private final Player player = proxy(Player.class, Map.of("getUniqueId", id));
        private final Enderman mob = proxy(Enderman.class, Map.of());

        private Fixture() {
            game.match = new MobArmyMatch();
            game.match.phase = MobArmyMatch.Phase.COMBAT;
            game.match.sides.add(side);
            side.members.put(id, "Tester");
        }

        private EntityChangeBlockEvent eat(Entity eater, Material block, int x, int y) {
            return new EntityChangeBlockEvent(eater, block(block, x, y), data(block));
        }

        private Block block(Material type, int x, int y) {
            return proxy(Block.class, Map.of("getWorld", world, "getLocation", new Location(world, x, y, 10),
                    "getX", x, "getY", y, "getZ", 10, "getType", type, "getBlockData", data(type)));
        }

        private BlockData data(Material material) {
            return proxy(BlockData.class, Map.of("getAsString", "minecraft:" + material.name().toLowerCase(Locale.ROOT),
                    "getMaterial", material));
        }
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (instance, method, args) -> {
            if (values.containsKey(method.getName())) return values.get(method.getName());
            throw new AssertionError(method.getName());
        }));
    }
}
