package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpScoreboardTest {

    @Test
    void battleTitleShowsAndCountsDownRemainingTime() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        LuckyJumpMatch match = new LuckyJumpMatch(UUID.randomUUID(), List.of(
                new LuckyJumpMatch.RosterEntry(a, "A", null), new LuckyJumpMatch.RosterEntry(b, "B", null)), 0);
        match.ready();
        for (int i = 0; i < LuckyJumpMatch.RACE_TICKS; i++) match.tick(true);
        LuckyJumpScoreboard board = new LuckyJumpScoreboard(() -> match);
        assertEquals(title("10:00"), board.getTitle());
        for (int i = 0; i < 20; i++) match.tick(true);
        assertEquals(title("9:59"), board.getTitle());
    }

    private static net.kyori.adventure.text.Component title(String time) {
        return net.kyori.adventure.text.Component.text("LuckyJump (")
                .append(net.kyori.adventure.text.Component.text(time, net.kyori.adventure.text.format.NamedTextColor.AQUA))
                .append(net.kyori.adventure.text.Component.text(")"));
    }

    @Test
    void ranksGloballyAndPagesWithoutLosingPlayers() {
        List<LuckyJumpMatch.RosterEntry> roster = new ArrayList<>();
        for (int i = 0; i < 16; i++) roster.add(new LuckyJumpMatch.RosterEntry(UUID.randomUUID(), "Player" + i, "side" + i));
        LuckyJumpMatch m = new LuckyJumpMatch(UUID.randomUUID(), roster, 2);
        m.ready();
        assertTrue(m.checkpoint(roster.get(14).playerId(), 1));
        assertTrue(m.checkpoint(roster.get(13).playerId(), 1));
        LuckyJumpScoreboard board = new LuckyJumpScoreboard(() -> m);
        List<UUID> ranked = board.rankedPlayers(m);
        assertEquals(roster.get(13).playerId(), ranked.get(0));
        assertEquals(roster.get(14).playerId(), ranked.get(1));
        assertEquals(roster.get(0).playerId(), ranked.get(2));
        assertEquals(16, ranked.size());
        assertEquals(1, board.getLineValue(null, 0));
        assertEquals(0, board.getLineValue(null, 2));
        assertTrue(board.page(m, 0).size() <= 15);
        assertTrue(board.page(m, 1).size() <= 15);
        assertEquals(16, new java.util.HashSet<>(ranked).size());
        assertEquals(13, board.page(m, 0).size());
        assertEquals(3, board.page(m, 1).size());
        assertEquals(net.kyori.adventure.text.format.NamedTextColor.RED, board.getLineValueColor(null, 0));
        assertEquals(null, board.getLineValue(null, 13));
        assertEquals(
                net.kyori.adventure.text.Component
                        .text("LuckyJump (")
                        .append(net.kyori.adventure.text.Component.text("10:00", net.kyori.adventure.text.format.NamedTextColor.AQUA))
                        .append(net.kyori.adventure.text.Component.text(")")), board.getTitle()
        );
        assertEquals(net.kyori.adventure.text.format.NamedTextColor.GRAY, board.page(m, 0).get(0).color());
        assertTrue(board.page(m, 0).stream().allMatch(line -> line instanceof net.kyori.adventure.text.TextComponent));
    }

    @Test
    void playersOnTheSameTeamShareAColor() {
        LuckyJumpParticipant first = new LuckyJumpParticipant(UUID.randomUUID(), "A", "team-0");
        LuckyJumpParticipant teammate = new LuckyJumpParticipant(UUID.randomUUID(), "B", "team-0");
        LuckyJumpParticipant opponent = new LuckyJumpParticipant(UUID.randomUUID(), "C", "team-1");
        assertEquals(LuckyJumpColors.name(first).color(), LuckyJumpColors.name(teammate).color());
        assertEquals(net.kyori.adventure.text.format.NamedTextColor.RED, LuckyJumpColors.name(first).color());
        assertEquals(net.kyori.adventure.text.format.NamedTextColor.BLUE, LuckyJumpColors.name(opponent).color());
    }

    @Test
    void combatRankingUpdatesRemainingLivesAfterDeaths() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        LuckyJumpMatch m = new LuckyJumpMatch(
                UUID.randomUUID(),
                List.of(new LuckyJumpMatch.RosterEntry(a, "A", null), new LuckyJumpMatch.RosterEntry(b, "B", null), new LuckyJumpMatch.RosterEntry(c, "C", null)),
                0
        );
        m.ready();
        for (int i = 0; i < 12000; i++) m.tick(true);
        m.arenaDeath(a, UUID.randomUUID(), b);
        m.forfeit(c, UUID.randomUUID());
        LuckyJumpScoreboard board = new LuckyJumpScoreboard(() -> m);
        assertEquals(List.of(b, a), board.rankedPlayers(m));
        assertEquals(3, board.getLineValue(null, 0));
        assertEquals(2, board.getLineValue(null, 1));
        m.arenaDeath(a, UUID.randomUUID(), b);
        assertEquals(1, board.getLineValue(null, 1));
        m.arenaDeath(a, UUID.randomUUID(), b);
        assertEquals(List.of(b), board.rankedPlayers(m));
    }

}



