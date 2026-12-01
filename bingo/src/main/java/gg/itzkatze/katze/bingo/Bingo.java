package gg.itzkatze.katze.bingo;

import gg.itzkatze.katze.bingo.board.BingoObjectiveCatalog;
import gg.itzkatze.katze.bingo.match.BingoMatch;
import gg.itzkatze.katze.bingo.gui.BingoSettingsGUI;
import gg.itzkatze.katze.bingo.match.BingoMatchManager;
import gg.itzkatze.katze.bingo.match.BingoEntryPolicy;
import gg.itzkatze.katze.game.entry.GameEntryPolicy;
import gg.itzkatze.katze.bingo.pack.BingoResourcePack;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.challenges.ChallengeType;
import gg.itzkatze.katze.challenges.TimerSpec;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.configuration.ChallengeSettingsManager;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.text.TextArg;
import gg.itzkatze.katze.scoreboard.ScoreboardContent;
import gg.itzkatze.katze.recipe.RecipeCommand;
import gg.itzkatze.katze.util.StringUtility;
import gg.itzkatze.katze.util.KatzeColor;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.ArrayList;

public final class Bingo implements Challenge {
    private final BingoResourcePack pack = new BingoResourcePack();
    private final BingoMatchManager matches = new BingoMatchManager(new BingoObjectiveCatalog(), pack);
    private final ChallengeSettingsManager settings = new ChallengeSettingsManager(this, BingoSettings.Option.class);
    private final BingoScoreboard scoreboard = new BingoScoreboard(matches);

    @Override public GameEntryPolicy getEntryPolicy() { return new BingoEntryPolicy(matches, pack); }
    @Override public Component getEnableError() { return pack.configurationError(); }
    @Override public Component getStartError() { return matches.startError(); }
    @Override public void onEnable() {
        matches.load();
        pack.enable();
        if (!ChallengeManager.isGameStarted()) Bukkit.getOnlinePlayers().forEach(BingoGuideBook::give);
    }
    @Override public void onDisable() {
        pack.disable();
        Bukkit.getOnlinePlayers().forEach(BingoGuideBook::remove);
    }
    @Override public void onGameStart() {
        Bukkit.getOnlinePlayers().stream()
                .filter(player -> KatzePlayer.adapt(player).isParticipating())
                .forEach(BingoGuideBook::remove);
        matches.start();
    }
    @Override public void onLobbyJoin(@NotNull KatzePlayer player) {
        Player bukkitPlayer = player.getPlayer();
        if (bukkitPlayer != null) BingoGuideBook.give(bukkitPlayer);
    }
    @Override public void onGameReset() { matches.reset(); }
    @Override public void saveData() { matches.save(); }
    @Override public void loadData() { matches.load(); }
    @Override public void validateRestoredGame() {
        if (!matches.started()) throw new IllegalStateException("The saved Bingo round is missing bingo.json match data");
        matches.catalog().enabled();
    }
    @Override public ChallengeType getType() { return ChallengeType.BINGO; }
    @Override public List<KatzeCommand> getCommands() { return List.of(new BingoCommand(matches), new RecipeCommand()); }
    @Override public List<Listener> getListeners() { return List.of(pack, new BingoListener(matches)); }
    @Override public List<Runnable> getTasks() { return List.of(matches::tick); }
    @Override public TimerSpec getTimerSpec() { return new TimerSpec(GameTimer.Mode.COUNT_UP, 0); }
    @Override public ScoreboardContent getScoreboardContent() { return scoreboard; }
    @Override public ChallengeSettingsManager getSettingsManager() { return settings; }
    @Override public KatzeGUI getSettingsGUI() { return new BingoSettingsGUI(); }
    @Override public boolean showScoreboard(KatzePlayer player) {
        return matches.packReady(player.getUuid()) && matches.viewed(player.getUuid()) != null && !matches.hidden(player.getUuid());
    }
    @Override public Component getActionbar(KatzePlayer player, boolean running, int seconds) {
        if (!ChallengeManager.isGameStarted()) return Component.empty();
        var match = matches.viewed(player.getUuid());
        if (match == null || match.result != BingoMatch.Result.ACTIVE || match.remaining < 0) return Component.empty();
        return Component.text(StringUtility.formatTime(match.remaining), KatzeColor.WHITE);
    }
    @Override public int getActionbarPriority() { return 200; }
    @Override public List<Component> getSpectatorInfo(KatzePlayer target) {
        var match = matches.assigned(target.getUuid());
        return match == null ? List.of() : List.of(scoreboard.status(match));
    }

    @Override public List<Component> getReplayInfo(KatzePlayer target) {
        var match = matches.assigned(target.getUuid());
        if (match == null) return List.of();
        List<Component> lines = new ArrayList<>();
        for (int side = 0; side < match.competitors.size(); side++) lines.add(Component.translatable("katze.replay.sidebar.competitor",
                TextArg.text("name", match.competitors.get(side).name()), TextArg.number("points", match.tiles(side))));
        if (match.remaining >= 0) lines.add(Component.translatable("katze.replay.sidebar.remaining",
                TextArg.text("time", StringUtility.formatTime(match.remaining))));
        lines.add(scoreboard.status(match));
        return lines;
    }
}
