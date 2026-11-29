package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpMatchTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void identifiesSkippedCheckpointsButNotPreviouslyReachedOnes() {
        LuckyJumpParticipant participant = new LuckyJumpParticipant(UUID.randomUUID(), "A", "side");
        assertTrue(LuckyJumpGame.skippedCheckpoint(participant, 2));
        assertFalse(LuckyJumpGame.skippedCheckpoint(participant, 1));
        assertTrue(participant.checkpoint(1, 3));
        assertFalse(LuckyJumpGame.skippedCheckpoint(participant, 1));
        assertTrue(LuckyJumpGame.skippedCheckpoint(participant, 3));
    }

    private LuckyJumpMatch match() {
        return new LuckyJumpMatch(UUID.randomUUID(), List.of(new LuckyJumpMatch.RosterEntry(a, "A", "a"), new LuckyJumpMatch.RosterEntry(b, "B", "b")), 2);
    }

    private void ticks(LuckyJumpMatch match, int count) {for (int i = 0; i < count; i++) match.tick(true);}

    @Test
    void deadlinesUseRunningTicksAndEarlierLimit() {
        LuckyJumpMatch match = match();
        ticks(match, 100);
        assertEquals(0, match.raceTicks());
        match.ready();
        match.tick(false);
        assertEquals(0, match.raceTicks());
        ticks(match, 100);
        assertTrue(match.checkpoint(a, 1));
        assertTrue(match.checkpoint(a, 2));
        assertTrue(match.finish(a));
        ticks(match, 599);
        assertEquals(LuckyJumpMatch.Phase.FINISH_COUNTDOWN, match.phase());
        match.tick(true);
        assertEquals(LuckyJumpMatch.Phase.COMBAT, match.phase());
        assertEquals(3, match.participant(a).lives());
        LuckyJumpMatch late = match();
        late.ready();
        ticks(late, 11800);
        assertTrue(late.checkpoint(a, 1));
        assertTrue(late.checkpoint(a, 2));
        assertTrue(late.finish(a));
        ticks(late, 200);
        assertEquals(LuckyJumpMatch.Phase.COMBAT, late.phase());
        LuckyJumpMatch noFinish = match();
        noFinish.ready();
        ticks(noFinish, 12000);
        assertEquals(LuckyJumpMatch.Phase.COMBAT, noFinish.phase());
    }

    @Test
    void checkpointAndFinishAreStrictlyOnceAndOrdered() {
        LuckyJumpMatch match = match();
        match.ready();
        assertFalse(match.checkpoint(a, 0));
        assertFalse(match.checkpoint(a, 2));
        assertFalse(match.finish(a));
        assertTrue(match.checkpoint(a, 1));
        assertFalse(match.checkpoint(a, 1));
        assertTrue(match.checkpoint(a, 2));
        assertFalse(match.checkpoint(a, 3));
        assertTrue(match.finish(a));
        assertFalse(match.finish(a));
        assertTrue(match.participant(a).rewarded());
        assertFalse(match.checkpoint(UUID.randomUUID(), 1));
    }

    @Test
    void failureAndReturnIncidentsAreIdempotent() {
        LuckyJumpMatch match = match();
        match.ready();
        UUID incident = UUID.randomUUID();
        UUID departure = UUID.randomUUID();
        assertTrue(match.raceFailure(a, incident));
        assertFalse(match.raceFailure(a, incident));
        assertTrue(match.markReturn(a, departure));
        assertFalse(match.markReturn(a, departure));
        assertEquals(1, match.participant(a).jumpFails());
        assertTrue(match.completeReturn(a, departure));
        assertFalse(match.completeReturn(a, departure));
        assertEquals(2, match.participant(a).jumpFails());
        assertEquals(0, match.participant(a).arenaDeaths());
    }

}
