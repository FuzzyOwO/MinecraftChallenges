package gg.itzkatze.katze.luckyjump;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpPersistenceTest {

    @TempDir
    Path temp;

    @Test
    void restoresClockProgressIncidentsAndOneTimeActions() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), incident = UUID.randomUUID(), departure = UUID.randomUUID();
        LuckyJumpMatch original = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(a, "A", "one"), new LuckyJumpMatch.RosterEntry(b, "B", "two")),
                1
        );
        original.ready();
        original.checkpoint(a, 1);
        original.finish(a);
        original.raceFailure(b, incident);
        original.markReturn(b, departure);
        for (int i = 0; i < 123; i++) original.tick(true);
        JsonObject extension = new JsonObject();
        extension.addProperty("savedWorld", "owned-world");
        LuckyJumpSnapshot snapshot = LuckyJumpSnapshot.capture("test-client", original, Map.of("module", "hash"), extension);
        LuckyJumpPersistence persistence = new LuckyJumpPersistence(temp.resolve("round.json"), "test-client");
        persistence.save(snapshot);
        LuckyJumpSnapshot loaded = persistence.load();
        persistence.validate(loaded, Map.of("module", "hash"));
        LuckyJumpMatch restored = loaded.restoreMatch();
        assertEquals(original.roundId(), restored.roundId());
        assertEquals(123, restored.raceTicks());
        assertEquals(477, restored.remainingCombatTicks());
        assertTrue(restored.participant(a).rewarded());
        assertEquals(departure, restored.participant(b).pendingReturn());
        assertFalse(restored.raceFailure(b, incident));
        assertTrue(restored.completeReturn(b, departure));
        assertFalse(restored.finish(a));
        assertEquals("owned-world", loaded.extensions().get("savedWorld").getAsString());
    }

    @Test
    void rejectsChangedAssetsVersionAndMissingFieldsWithoutOverwritingSave() throws Exception {
        LuckyJumpMatch m = new LuckyJumpMatch(UUID.randomUUID(), List.of(new LuckyJumpMatch.RosterEntry(UUID.randomUUID(), "A", "one")), 0);
        LuckyJumpPersistence p = new LuckyJumpPersistence(temp.resolve("round.json"), "test-client");
        p.save(LuckyJumpSnapshot.capture("test-client", m, Map.of("module", "old"), new JsonObject()));
        assertThrows(IllegalArgumentException.class, () -> p.validate(p.load(), Map.of("module", "new")));
        String original = java.nio.file.Files.readString(temp.resolve("round.json"));
        assertTrue(original.contains("old"));
        java.nio.file.Files.writeString(temp.resolve("round.json"), "{\"schemaVersion\":1}");
        assertThrows(IllegalArgumentException.class, p::load);
    }

}
