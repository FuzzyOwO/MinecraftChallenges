package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.challenges.ChallengeType;
import gg.itzkatze.katze.challenges.TimerSpec;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.configuration.ChallengeSettingsManager;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.entry.GameEntryPolicy;
import gg.itzkatze.katze.gui.KatzeGUI;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.scoreboard.ScoreboardContent;
import gg.itzkatze.katze.text.TextArg;
import net.kyori.adventure.text.Component;
import org.bukkit.event.Listener;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;
import java.util.Objects;

public final class MobArmy implements Challenge {

    final ChallengeSettingsManager settings = new ChallengeSettingsManager(this, MobArmySettings.class);
    final MobArmyGame game = new MobArmyGame(this);

    @Override public GameEntryPolicy getEntryPolicy() { return new MobArmyEntryPolicy(game); }

    @Override
    public void onEnable() {
        game.installLimits();
        game.load();
        game.enable();
        if (!ChallengeManager.isGameStarted()) Bukkit.getOnlinePlayers().forEach(MobArmyGuideBook::give);
    }

    @Override
    public void onDisable() {
        game.disable();
        Bukkit.getOnlinePlayers().forEach(MobArmyGuideBook::remove);
    }

    @Override
    public void onGameStart() {
        Bukkit.getOnlinePlayers().stream()
                .filter(player -> KatzePlayer.adapt(player).isParticipating())
                .forEach(MobArmyGuideBook::remove);
        game.start();
    }

    @Override
    public void onLobbyJoin(@NotNull KatzePlayer player) {
        Player bukkitPlayer = player.getPlayer();
        if (bukkitPlayer != null) MobArmyGuideBook.give(bukkitPlayer);
    }

    @Override
    public void onGameReset() {game.reset();}

    @Override
    public void saveData() {game.save();}

    @Override
    public void loadData() {game.load();}

    @Override
    public void validateRestoredGame() {game.restore();}

    @Override
    public Component getStartError() {
        game.arena.template();
        return game.roster().size() < 2 ? Component.translatable("katze.mobarmy.error.sides") : null;
    }

    @Override
    public @NonNull ChallengeType getType() {return ChallengeType.MOB_ARMY;}

    @Override
    public @NonNull List<KatzeCommand> getCommands() {return MobArmyCommand.commands(game);}

    @Override
    public @NonNull List<Listener> getListeners() {return List.of(new MobArmyListener(game), new MobArmyArenaListener(game));}

    @Override
    public @NonNull List<Runnable> getTasks() {return List.of();}

    @Override
    public ChallengeSettingsManager getSettingsManager() {return settings;}

    @Override
    public KatzeGUI getSettingsGUI() {return new MobArmyMenus.Settings(this);}

    @Override
    public TimerSpec getTimerSpec() {
        return new TimerSpec(GameTimer.Mode.COUNT_DOWN, ((MobArmySettings.Duration) settings.getState(MobArmySettings.COLLECTION_DURATION)).minutes() * 60);
    }

    @Override
    public void onTimerElapsed() {
        if (game.match != null && game.match.phase == MobArmyMatch.Phase.COLLECTION) {
            KatzeGames.get().getServer().getScheduler().runTask(KatzeGames.get(), game::configure);
        }
    }

    @Override
    public boolean allowsCombination(ChallengeType type) {
        return type == ChallengeType.MOB_ARMY || type == ChallengeType.RANDOMIZER || type == ChallengeType.ITEM_RAIN;
    }

    @Override
    public boolean allowsGameplay(ChallengeType type) {
        if (type == ChallengeType.MOB_ARMY) return true;
        if (type == ChallengeType.RANDOMIZER) return game.match == null || game.match.phase != MobArmyMatch.Phase.RESULTS;
        return game.match == null || game.match.phase == MobArmyMatch.Phase.COLLECTION;
    }

    @Override
    public boolean locksChallengeSelection() {return true;}

    @Override
    public boolean requiresCombatDamage() {return game.combat();}

    @Override
    public Inventory getBackpack(KatzePlayer player) {
        var side = game.side(player.getUuid());
        return side == null || !settings.isEnabled(MobArmySettings.BACKPACK) ? null : game.backpack(side).getInventory();
    }

    @Override
    public Component getActionbar(@NonNull KatzePlayer player, boolean running, int seconds) {
        if (game.match == null || game.match.phase == MobArmyMatch.Phase.COLLECTION) return null;
        if (game.preparingArena) return Component.translatable("katze.mobarmy.arena.preparing");
        if (!running && game.match.phase != MobArmyMatch.Phase.RESULTS) return Component.translatable("katze.game.timer.paused");
        var side = game.side(player.getUuid());
        if (side != null && side.preparing) return Component.translatable("katze.mobarmy.arena.preparing");
        if (side != null && side.roofTicks.containsKey(player.getUuid())) {
            return Component.translatable("katze.mobarmy.roof", TextArg.number("seconds", (side.roofTicks.get(player.getUuid()) + 19) / 20));
        }
        return Component.translatable("katze.mobarmy.phase." + game.match.phase.name().toLowerCase(Locale.ROOT));
    }

    @Override
    public int getActionbarPriority() {return 250;}

    @Override
    public @Nullable ScoreboardContent getScoreboardContent() {return game.scoreboard;}

    @Override
    public boolean showScoreboard(@NotNull KatzePlayer player) {return game.scoreboard.applicable(player.getUuid());}

    @Override
    public @NonNull List<Component> getSpectatorInfo(KatzePlayer target) {
        var side = game.side(target.getUuid());
        return side == null ? List.of() : List.of(
                Component.text(side.name()),
                Component.translatable("katze.mobarmy.collected", TextArg.number("count", side.mobs.size()))
        );
    }

    @Override
    public @NonNull List<Component> getReplayInfo(@NonNull KatzePlayer target) {
        if (game.match == null) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("katze.mobarmy.phase." + game.match.phase.name().toLowerCase(Locale.ROOT)));
        var side = game.side(target.getUuid());
        if (side == null) return lines;
        lines.add(Component.translatable("katze.replay.sidebar.team_collection", TextArg.number("count", side.mobs.size())));
        if (game.combat()) {
            var opponents = game.match.opponents(side);
            if (!opponents.isEmpty()) lines.add(Component.translatable("katze.replay.sidebar.opponent",
                    TextArg.text("player", opponents.get(Math.min(side.opponent, opponents.size() - 1)).name())));
            lines.add(Component.translatable("katze.replay.sidebar.wave", TextArg.number("wave", side.wave + 1)));
            lines.add(Component.translatable("katze.replay.sidebar.mobs_left", TextArg.number("count", side.live.size() + side.queue.size() + side.summons.size())));
            lines.add(Component.translatable("katze.replay.sidebar.battle_time", TextArg.text("time", MobArmyGame.time(side))));
            lines.add(Component.translatable("katze.replay.sidebar.deaths", TextArg.number("count", side.deaths.getOrDefault(target.getUuid(), 0))));
            Long respawn = side.roofTicks.get(target.getUuid());
            if (respawn != null) lines.add(Component.translatable("katze.replay.sidebar.respawn", TextArg.number("seconds", (respawn + 19) / 20)));
        }
        return lines;
    }

    @Override
    public @NonNull List<Entity> getReplayEntities(UUID round) {
        return game.match == null ? List.of() : game.match.replayEntities(round).stream().map(Bukkit::getEntity).filter(Objects::nonNull).toList();
    }

}
