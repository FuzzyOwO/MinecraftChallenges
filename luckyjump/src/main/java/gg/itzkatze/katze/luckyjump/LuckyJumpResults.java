package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.level.LevelStore;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.TextArg;
import gg.itzkatze.katze.text.Texts;
import gg.itzkatze.katze.util.KatzeColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class LuckyJumpResults {

    private final Consumer<Component> output;
    private final BiConsumer<UUID, Component> personal;
    private final BiConsumer<UUID, Title> titles;
    private final Consumer<LuckyJumpParticipant> winnerReward;

    public LuckyJumpResults() {
        this(
                KatzeGames::broadcast, (id, message) -> {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) KatzePlayer.adapt(player).sendMessage(message);
                }, (id, title) -> {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) player.showTitle(Title.title(Texts.render(title.title(), player), Texts.render(title.subtitle(), player), title.times()));
                }, participant -> LevelStore.get().grant(participant.playerId(), participant.name(), 250)
        );
    }

    public LuckyJumpResults(Consumer<Component> output) {this(output, (id, message) -> {});}

    public LuckyJumpResults(Consumer<Component> output, BiConsumer<UUID, Component> personal) {this(output, personal, (id, title) -> {});}

    public LuckyJumpResults(Consumer<Component> output, BiConsumer<UUID, Component> personal, BiConsumer<UUID, Title> titles) {
        this(output, personal, titles, participant -> {});
    }

    LuckyJumpResults(Consumer<Component> output, BiConsumer<UUID, Component> personal, BiConsumer<UUID, Title> titles, Consumer<LuckyJumpParticipant> winnerReward) {
        this.output = Objects.requireNonNull(output);
        this.personal = Objects.requireNonNull(personal);
        this.titles = Objects.requireNonNull(titles);
        this.winnerReward = Objects.requireNonNull(winnerReward);
    }

    public boolean emit(LuckyJumpMatch match) {
        if (!match.markResultsEmitted()) return false;
        KatzeGames.getTimer().stop();
        LuckyJumpMatch.Outcome outcome = match.evaluateOutcome();
        Title winnerTitle = null;
        if (outcome.status() == LuckyJumpMatch.Outcome.Status.DRAW) {
            output.accept(Component.translatable("katze.luckyjump.result.draw"));
        } else {
            List<String> winners = match.participants().stream().filter(p -> p.sideId().equals(outcome.winningSideId())).map(LuckyJumpParticipant::name).toList();
            String winnerNames = String.join(", ", winners);
            winnerTitle = Title.title(
                    Component.text(winnerNames, KatzeColor.GOLD, TextDecoration.BOLD),
                    Component.translatable("katze.luckyjump.result.title_subtitle"),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(5), Duration.ofMillis(500))
            );
        }
        for (LuckyJumpParticipant participant : match.participants()) {
            UUID id = participant.playerId();
            boolean winner = outcome.status() == LuckyJumpMatch.Outcome.Status.WINNER && participant.sideId().equals(outcome.winningSideId());
            if (winner) {
                winnerReward.accept(participant);
                personal.accept(id, Component.translatable("katze.luckyjump.result.personal_win"));
            }
            personal.accept(id, Component.translatable("katze.luckyjump.result.header"));
            int points = participant.checkpoints() * 10 + (participant.finished() ? 10 : 0) + participant.kills() * 25 + (winner ? 250 : 0);
            personal.accept(id, Component.translatable("katze.luckyjump.result.points", TextArg.signed("points", points)));
            personal.accept(id, Component.translatable("katze.luckyjump.result.kills", TextArg.number("kills", participant.kills())));
            personal.accept(id, Component.translatable("katze.luckyjump.result.fails", TextArg.number("fails", participant.jumpFails())));
            personal.accept(id, Component.translatable("katze.luckyjump.result.deaths", TextArg.number("deaths", participant.arenaDeaths())));
            if (winnerTitle != null) titles.accept(id, winnerTitle);
        }
        return true;
    }

}
