package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpVictoryTest {

    @Test
    void battleTimeoutSelectsTheClosestPlayersTeamAndSurvivesRestore() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        LuckyJumpMatch match = new LuckyJumpMatch(UUID.randomUUID(), List.of(
                new LuckyJumpMatch.RosterEntry(a, "A", "team-a"), new LuckyJumpMatch.RosterEntry(b, "B", "team-b")), 0);
        match.ready();
        for (int i = 0; i < 12000; i++) match.tick(true);
        for (int i = 0; i < 12000; i++) match.tick(true);
        assertEquals(0, match.remainingBattleTicks());
        assertTrue(match.resolveTimeout(b));
        assertTrue(match.finishResults());
        assertEquals("team-b", LuckyJumpMatch.restore(match.snapshot()).evaluateOutcome().winningSideId());
    }

    @Test
    void finaleAnnouncesRequestedSecondsAndChangesBeaconColors() {
        assertTrue(LuckyJumpFinale.shouldAnnounce(60));
        assertTrue(LuckyJumpFinale.shouldAnnounce(30));
        assertTrue(LuckyJumpFinale.shouldAnnounce(15));
        assertTrue(LuckyJumpFinale.shouldAnnounce(10));
        assertTrue(LuckyJumpFinale.shouldAnnounce(1));
        assertFalse(LuckyJumpFinale.shouldAnnounce(29));
        assertEquals(org.bukkit.Material.GREEN_STAINED_GLASS, LuckyJumpFinale.glass(60, 0));
        assertEquals(org.bukkit.Material.YELLOW_STAINED_GLASS, LuckyJumpFinale.glass(30, 0));
        assertEquals(org.bukkit.Material.ORANGE_STAINED_GLASS, LuckyJumpFinale.glass(15, 0));
        assertEquals(org.bukkit.Material.RED_STAINED_GLASS, LuckyJumpFinale.glass(10, 0));
        assertEquals(org.bukkit.Material.WHITE_STAINED_GLASS, LuckyJumpFinale.glass(10, 10));
    }

    @Test
    void closestCandidateWinsAndTiesAreDeterministic() {
        UUID a = new UUID(0, 1), b = new UUID(0, 2);
        assertEquals(b, LuckyJumpFinale.nearest(List.of(new LuckyJumpFinale.Candidate(a, 9), new LuckyJumpFinale.Candidate(b, 4))));
        assertEquals(a, LuckyJumpFinale.nearest(List.of(new LuckyJumpFinale.Candidate(b, 4), new LuckyJumpFinale.Candidate(a, 4))));
    }

    @Test
    void teamsSurviveUntilFinalMemberAndDeathsAreDeduplicated() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        LuckyJumpMatch m = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(a, "A", "one"), new LuckyJumpMatch.RosterEntry(b, "B", "one"), new LuckyJumpMatch.RosterEntry(c, "C", "two")),
                0
        );
        m.ready();
        for (int i = 0; i < 12000; i++) m.tick(true);
        UUID death = UUID.randomUUID();
        assertTrue(m.arenaDeath(a, death, c));
        assertFalse(m.arenaDeath(a, death, c));
        assertEquals(2, m.participant(a).lives());
        assertEquals(1, m.participant(c).kills());
        assertTrue(m.arenaDeath(a, UUID.randomUUID(), b));
        assertEquals(0, m.participant(b).kills());
        assertTrue(m.arenaDeath(a, UUID.randomUUID(), null));
        assertEquals(LuckyJumpMatch.Outcome.Status.ONGOING, m.evaluateOutcome().status());
        assertTrue(m.forfeit(b, UUID.randomUUID()));
        assertEquals(LuckyJumpMatch.Outcome.Status.WINNER, m.evaluateOutcome().status());
        assertEquals("two", m.evaluateOutcome().winningSideId());
        assertEquals(0, m.participant(b).arenaDeaths());
        assertTrue(m.forfeit(c, UUID.randomUUID()));
        assertEquals(LuckyJumpMatch.Outcome.Status.DRAW, m.evaluateOutcome().status());
    }

}
