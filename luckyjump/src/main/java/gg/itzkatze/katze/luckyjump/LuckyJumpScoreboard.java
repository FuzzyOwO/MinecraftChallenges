package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.scoreboard.ScoreboardContent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

public final class LuckyJumpScoreboard implements ScoreboardContent {

    private static final int PAGE_SIZE = 13;
    private final Supplier<LuckyJumpMatch> match;

    public LuckyJumpScoreboard(Supplier<LuckyJumpMatch> match) {this.match = match;}

    @Override
    public Component getTitle() {
        LuckyJumpMatch current = match.get();
        if (current == null || (current.phase() != LuckyJumpMatch.Phase.RACING && current.phase() != LuckyJumpMatch.Phase.FINISH_COUNTDOWN && current.phase() != LuckyJumpMatch.Phase.COMBAT)) return Component.text(
                "LuckyJump");
        int ticks = current.phase() == LuckyJumpMatch.Phase.COMBAT ? current.remainingBattleTicks() : current.remainingCombatTicks();
        int seconds = (ticks + 19) / 20;
        return Component.text("LuckyJump (").append(Component.text(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60), NamedTextColor.AQUA)).append(
                Component.text(")"));
    }

    @Override
    public int getPriority() {return 250;}

    @Override
    public Component[] getLines(KatzePlayer player) {
        LuckyJumpMatch current = match.get();
        if (current == null) return new Component[0];
        return page(current, (int) (current.activeTicks() / 100)).toArray(Component[]::new);
    }

    @Override
    public Integer getLineValue(KatzePlayer player, int index) {
        LuckyJumpMatch current = match.get();
        if (current == null) return null;
        List<UUID> ranked = rankedPlayers(current);
        int pages = Math.max(1, (ranked.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int position = Math.floorMod((int) (current.activeTicks() / 100), pages) * PAGE_SIZE + index;
        if (index < 0 || index >= PAGE_SIZE || position >= ranked.size()) return null;
        LuckyJumpParticipant participant = current.participant(ranked.get(position));
        return current.phase() == LuckyJumpMatch.Phase.COMBAT || current.phase() == LuckyJumpMatch.Phase.RESULTS ? participant.lives() : participant.checkpoints();
    }

    @Override
    public TextColor getLineValueColor(KatzePlayer player, int index) {return NamedTextColor.RED;}

    public List<UUID> rankedPlayers(LuckyJumpMatch current) {
        boolean combat = current.phase() == LuckyJumpMatch.Phase.COMBAT || current.phase() == LuckyJumpMatch.Phase.RESULTS;
        List<LuckyJumpParticipant> ranked = new ArrayList<>(current.participants());
        if (combat) ranked.removeIf(participant -> !participant.alive());
        Comparator<LuckyJumpParticipant> comparator = combat
                ? Comparator.comparingInt(LuckyJumpParticipant::lives).reversed()
                : Comparator.comparingInt(LuckyJumpParticipant::checkpoints).reversed();
        ranked.sort(comparator);
        return ranked.stream().map(LuckyJumpParticipant::playerId).toList();
    }

    public List<Component> page(LuckyJumpMatch current, int pageIndex) {
        List<UUID> ranked = rankedPlayers(current);
        int pages = Math.max(1, (ranked.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int selected = Math.floorMod(pageIndex, pages);
        boolean combat = current.phase() == LuckyJumpMatch.Phase.COMBAT || current.phase() == LuckyJumpMatch.Phase.RESULTS;
        List<Component> lines = new ArrayList<>();
        int start = selected * PAGE_SIZE;
        for (int index = start; index < Math.min(start + PAGE_SIZE, ranked.size()); index++) {
            LuckyJumpParticipant participant = current.participant(ranked.get(index));
            Component name = LuckyJumpColors.name(participant);
            lines.add(participant.sideId().startsWith("team-") ? name : name.color(NamedTextColor.GRAY));
        }
        return List.copyOf(lines);
    }

}



