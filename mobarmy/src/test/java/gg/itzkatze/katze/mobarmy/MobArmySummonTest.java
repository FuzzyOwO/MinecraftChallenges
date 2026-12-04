package gg.itzkatze.katze.mobarmy;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MobArmySummonTest {

    private static final List<CreatureSpawnEvent.SpawnReason> SUMMONS = List.of(CreatureSpawnEvent.SpawnReason.SPAWNER_EGG,
            CreatureSpawnEvent.SpawnReason.DISPENSE_EGG, CreatureSpawnEvent.SpawnReason.BUILD_IRONGOLEM,
            CreatureSpawnEvent.SpawnReason.BUILD_COPPERGOLEM, CreatureSpawnEvent.SpawnReason.BUILD_SNOWMAN,
            CreatureSpawnEvent.SpawnReason.BUILD_WITHER, CreatureSpawnEvent.SpawnReason.BREEDING, CreatureSpawnEvent.SpawnReason.BUCKET);
    private static final List<CreatureSpawnEvent.SpawnReason> OTHER = List.of(CreatureSpawnEvent.SpawnReason.CUSTOM,
            CreatureSpawnEvent.SpawnReason.NATURAL, CreatureSpawnEvent.SpawnReason.SPAWNER, CreatureSpawnEvent.SpawnReason.REINFORCEMENTS,
            CreatureSpawnEvent.SpawnReason.SLIME_SPLIT, CreatureSpawnEvent.SpawnReason.COMMAND, CreatureSpawnEvent.SpawnReason.DEFAULT);

    @Test void onlyPlayerSummonsAreCountedWhileWaveAndNaturalSpawnsAreFree() {
        for (var reason : SUMMONS) assertTrue(MobArmyListener.summonReason(reason), reason.name());
        for (var reason : OTHER) assertFalse(MobArmyListener.summonReason(reason), reason.name());
    }

    @Test void tenSummonsOfATypeAreAllowedAndTheEleventhIsRejected() {
        var game = game();
        var side = game.match.sides.getFirst();
        game.match.prepareWave(side);
        List<String> flags = new ArrayList<>();
        for (int i = 0; i < MobArmyMatch.SUMMON_LIMIT; i++) assertTrue(game.summon(side, golem(flags)));
        assertTrue(flags.containsAll(List.of("persistent", "removeWhenFarAway")));
        assertFalse(game.summon(side, golem(flags)));
        assertEquals(MobArmyMatch.SUMMON_LIMIT, side.summonSpawns.get(EntityType.IRON_GOLEM.name()).intValue());
        assertEquals(MobArmyMatch.SUMMON_LIMIT, side.summons.size());
        assertTrue(game.match.summon(side, UUID.randomUUID(), EntityType.SNOW_GOLEM.name()));
    }

    @Test void eachCappedTypeIsAnnouncedOncePerWave() {
        var game = game();
        var side = game.match.sides.getFirst();
        game.match.prepareWave(side);
        String golemType = EntityType.IRON_GOLEM.name();
        assertTrue(game.match.notifySummon(side, golemType));
        assertFalse(game.match.notifySummon(side, golemType));
        assertTrue(game.match.notifySummon(side, EntityType.SNOW_GOLEM.name()));
        game.match.prepareWave(side);
        assertTrue(game.match.notifySummon(side, golemType));
    }

    @Test void livingSummonsHoldTheWaveOpenUntilTheyDie() {
        var game = game();
        var side = game.match.sides.getFirst();
        game.match.prepareWave(side);
        assertTrue(game.match.waveComplete(side));
        var helper = golem(new ArrayList<>());
        assertTrue(game.summon(side, helper));
        assertFalse(game.match.waveComplete(side));
        assertThrows(IllegalStateException.class, () -> game.match.advance(side));
        game.died(helper);
        assertTrue(side.summons.isEmpty());
        assertTrue(game.match.waveComplete(side));
    }

    private static MobArmyGame game() {
        var game = new MobArmy().game;
        game.match = new MobArmyMatch();
        game.match.phase = MobArmyMatch.Phase.COMBAT;
        for (int i = 0; i < 2; i++) game.match.sides.add(new MobArmyMatch.Side());
        return game;
    }

    private static IronGolem golem(List<String> flags) {
        var id = UUID.randomUUID();
        return (IronGolem) Proxy.newProxyInstance(IronGolem.class.getClassLoader(), new Class<?>[]{IronGolem.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getType" -> EntityType.IRON_GOLEM;
                    case "setPersistent" -> flags.add("persistent");
                    case "setRemoveWhenFarAway" -> flags.add("removeWhenFarAway");
                    default -> throw new AssertionError(method.getName());
                });
    }
}
