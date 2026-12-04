package gg.itzkatze.katze.luckyjump;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpResultsTest {

    @Test
    void emitsWinnerAndAllFrozenRowsOnce() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        LuckyJumpMatch m = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(a, "A", "one"), new LuckyJumpMatch.RosterEntry(b, "B", "one"), new LuckyJumpMatch.RosterEntry(c, "C", "two")),
                0
        );
        m.ready();
        for (int i = 0; i < 12000; i++) m.tick(true);
        m.forfeit(c, UUID.randomUUID());
        assertTrue(m.finishResults());
        List<Component> messages = new ArrayList<>();
        java.util.Map<UUID, java.util.List<Component>> personal = new java.util.HashMap<>();
        java.util.Map<UUID, net.kyori.adventure.title.Title> titles = new java.util.HashMap<>();
        List<UUID> rewarded = new ArrayList<>();
        LuckyJumpResults results = new LuckyJumpResults(
                messages::add,
                (id, message) -> personal.computeIfAbsent(id, key -> new java.util.ArrayList<>()).add(message),
                titles::put,
                participant -> rewarded.add(participant.playerId())
        );
        assertTrue(results.emit(m));
        assertFalse(results.emit(m));
        assertEquals(java.util.Set.of(a, b), java.util.Set.copyOf(rewarded));
        assertEquals(2, rewarded.size());
        assertEquals(0, messages.size());
        assertEquals(java.util.Set.of(a, b, c), personal.keySet());
        assertEquals(6, personal.get(a).size());
        assertEquals(5, personal.get(c).size());
        assertEquals(java.util.Set.of(a, b, c), titles.keySet());
        assertEquals(Component.text("A, B", gg.itzkatze.katze.util.KatzeColor.GOLD, net.kyori.adventure.text.format.TextDecoration.BOLD), titles.get(a).title());
        assertEquals("katze.luckyjump.result.title_subtitle", ((net.kyori.adventure.text.TranslatableComponent) titles.get(a).subtitle()).key());
    }

    @Test
    void simultaneousEliminationProducesDraw() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        LuckyJumpMatch m = new LuckyJumpMatch(UUID.randomUUID(), List.of(new LuckyJumpMatch.RosterEntry(a, "A", null), new LuckyJumpMatch.RosterEntry(b, "B", null)), 0);
        m.ready();
        for (int i = 0; i < 12000; i++) m.tick(true);
        m.forfeit(a, UUID.randomUUID());
        m.forfeit(b, UUID.randomUUID());
        assertTrue(m.finishResults());
        List<Component> messages = new ArrayList<>();
        new LuckyJumpResults(messages::add).emit(m);
        assertEquals("katze.luckyjump.result.draw", ((net.kyori.adventure.text.TranslatableComponent) messages.get(0)).key());
    }

}


