package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.spectator.SpectatorManager;
import gg.itzkatze.katze.spectator.SpectatorReason;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MobArmyScoreboardTest {
    @Test void currentWaveRemainingCombinesQueueLiveAndSummonsPerType() {
        MobArmyMatch.Side side = new MobArmyMatch.Side();
        side.queue.add(mob("DROWNED"));
        side.queue.add(mob("DROWNED"));
        UUID live = UUID.randomUUID();
        side.live.put(live, new MobArmyMatch.LiveMob("entity-data", 0, 0, 0, 0, 0));
        side.summons.put(UUID.randomUUID(), "IRON_GOLEM");
        assertEquals(Map.of("DROWNED", 2, "ZOMBIE", 1, "IRON_GOLEM", 1),
                MobArmyScoreboard.remaining(side, id -> id.equals(live) ? "ZOMBIE" : null));
    }

    @Test void typesSortByCountDescendingAndAlphabeticallyOnTies() {
        MobArmyMatch.Side side = new MobArmyMatch.Side();
        side.queue.add(mob("ZOMBIE"));
        side.queue.add(mob("ZOMBIE"));
        side.queue.add(mob("DROWNED"));
        side.queue.add(mob("DROWNED"));
        side.queue.add(mob("CAVE_SPIDER"));
        assertEquals(List.of("DROWNED", "ZOMBIE", "CAVE_SPIDER"),
                List.copyOf(MobArmyScoreboard.remaining(side, id -> null).keySet()));
    }

    @Test void liveMobsWhoseEntityIsGoneAreSkipped() {
        MobArmyMatch.Side side = new MobArmyMatch.Side();
        side.live.put(UUID.randomUUID(), new MobArmyMatch.LiveMob("entity-data", 0, 0, 0, 0, 0));
        assertTrue(MobArmyScoreboard.remaining(side, id -> null).isEmpty());
    }

    @Test void clearedWaveHasNoRemainingTypes() {
        assertTrue(MobArmyScoreboard.remaining(new MobArmyMatch.Side(), id -> null).isEmpty());
    }

    @Test void sidebarIsReservedForSpectatorsDuringCombat() {
        MobArmy challenge = new MobArmy();
        UUID viewer = UUID.randomUUID();
        assertFalse(challenge.game.scoreboard.applicable(viewer));
        challenge.game.match = new MobArmyMatch();
        assertFalse(challenge.game.scoreboard.applicable(viewer));
        challenge.game.match.phase = MobArmyMatch.Phase.COMBAT;
        assertFalse(challenge.game.scoreboard.applicable(viewer));
    }

    @Test void participantWithStaleSpectatorReasonGetsNoSidebar() {
        MobArmy challenge = new MobArmy();
        UUID viewer = UUID.randomUUID();
        MobArmyMatch.Side side = new MobArmyMatch.Side();
        side.members.put(viewer, "Viewer");
        challenge.game.match = new MobArmyMatch();
        challenge.game.match.sides.add(side);
        challenge.game.match.phase = MobArmyMatch.Phase.COMBAT;
        SpectatorManager.restore(viewer, SpectatorReason.CHOSEN);
        try {
            assertFalse(challenge.game.scoreboard.applicable(viewer));
        } finally {
            SpectatorManager.remove(viewer);
        }
    }

    @Test void registeredSpectatorSeesTheSidebarDuringCombat() {
        MobArmy challenge = new MobArmy();
        UUID viewer = UUID.randomUUID();
        challenge.game.match = new MobArmyMatch();
        challenge.game.match.phase = MobArmyMatch.Phase.COMBAT;
        SpectatorManager.restore(viewer, SpectatorReason.CHOSEN);
        try {
            assertTrue(challenge.game.scoreboard.applicable(viewer));
        } finally {
            SpectatorManager.remove(viewer);
        }
    }

    private static MobArmyMatch.CapturedMob mob(String type) {
        MobArmyMatch.CapturedMob mob = new MobArmyMatch.CapturedMob();
        mob.type = type;
        mob.data = "entity-data";
        return mob;
    }
}
