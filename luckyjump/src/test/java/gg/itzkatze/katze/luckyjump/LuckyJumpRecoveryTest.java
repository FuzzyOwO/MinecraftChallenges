package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.luckyjump.course.CourseDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpRecoveryTest {

    @Test
    void rejectsUnknownOrInvalidPendingOperations() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), incident = UUID.randomUUID();
        LuckyJumpMatch match = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(a, "A", "a"), new LuckyJumpMatch.RosterEntry(b, "B", "b")),
                0
        );
        match.ready();
        for (int i = 0; i < 12000; i++) match.tick(true);
        assertTrue(match.arenaDeath(a, incident, b));
        LuckyJumpRecovery.RuntimeState valid = new LuckyJumpRecovery.RuntimeState(
                new CourseDefinition(1, 0, 0), List.of(), Map.of(a, 0, b, 1), Map.of(),
                Set.of(a), List.of(), Map.of(), Map.of(), false, Set.of(), Map.of(a, new LuckyJumpGame.RespawnOperation(incident, 1)), Map.of()
        );
        assertDoesNotThrow(() -> LuckyJumpRecovery.validateRuntime(valid, match, 2));
        LuckyJumpRecovery.RuntimeState bad = new LuckyJumpRecovery.RuntimeState(
                new CourseDefinition(1, 0, 0), List.of(), Map.of(a, 0, b, 1), Map.of(),
                Set.of(a), List.of(), Map.of(), Map.of(), false, Set.of(), Map.of(a, new LuckyJumpGame.RespawnOperation(incident, 2)), Map.of()
        );
        assertThrows(IllegalArgumentException.class, () -> LuckyJumpRecovery.validateRuntime(bad, match, 2));
        LuckyJumpRecovery.RuntimeState missing = new LuckyJumpRecovery.RuntimeState(
                new CourseDefinition(1, 0, 0), List.of(), Map.of(a, 0, b, 1), Map.of(),
                Set.of(a), List.of(), Map.of(), Map.of(), false, Set.of(), Map.of(), Map.of()
        );
        assertThrows(IllegalArgumentException.class, () -> LuckyJumpRecovery.validateRuntime(missing, match, 2));
    }

}
