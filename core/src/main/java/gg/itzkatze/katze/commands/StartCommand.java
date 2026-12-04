package gg.itzkatze.katze.commands;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.commands.framework.CallerType;
import gg.itzkatze.katze.commands.framework.CommandCaller;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.game.GameLifecycleManager;
import gg.itzkatze.katze.game.entry.GameEntryService;
import gg.itzkatze.katze.game.GameWorldManager;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.SessionPersistence;
import gg.itzkatze.katze.game.StartCountdown;
import gg.itzkatze.katze.game.seed.SeedGenerator;
import gg.itzkatze.katze.spectator.SpectatorManager;
import gg.itzkatze.katze.util.KatzeColor;
import gg.itzkatze.katze.text.TextArg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionDefault;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class StartCommand extends KatzeCommand {
    private boolean preparing;

    public StartCommand() {
        super(
                "start",
                List.of(),
                CallerType.NONE,
                "/start",
                PermissionDefault.OP,
                "Command to start the configured game"
        );
    }

    @Override
    public void executeCommand(@NotNull CommandCaller caller, String[] args) {
        if (preparing || StartCountdown.isRunning()) {
            caller.sendMessage(Component.translatable("katze.game.start.already_starting").color(KatzeColor.RED));
            return;
        }
        prepare(caller, () -> SeedGenerator.prepare(() -> {
            if (!canStart(caller, true)) return;
            caller.sendMessage(Component.translatable("katze.game.start.countdown", TextArg.number("seconds", StartCountdown.SECONDS)).color(KatzeColor.LIME));
            StartCountdown.begin(() -> start(caller));
        }, reason -> caller.sendMessage(Component.text(reason).color(KatzeColor.RED))));
    }

    private void prepare(CommandCaller caller, Runnable proceed) {
        if (!canStart(caller, false)) return;
        var tasks = ChallengeManager.getActiveChallenges().stream().map(Challenge::prepareStart).toList();
        var ready = CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        preparing = true;
        if (!ready.isDone()) caller.sendMessage(Component.translatable("katze.game.start.preparing"));
        ready.whenComplete((ignored, failure) -> {
            Runnable continuation = () -> {
                preparing = false;
                if (failure != null) {
                    KatzeGames.get().getLogger().warning("Challenge start preparation failed: " + failure);
                    caller.sendMessage(Component.translatable("katze.game.start.failed").color(KatzeColor.RED));
                    return;
                }
                for (var task : tasks) {
                    Component error = task.join();
                    if (error == null) continue;
                    caller.sendMessage(error.color(KatzeColor.RED));
                    return;
                }
                if (canStart(caller, true)) proceed.run();
            };
            if (Bukkit.isPrimaryThread()) continuation.run();
            else Bukkit.getScheduler().runTask(KatzeGames.get(), continuation);
        });
    }

    private static boolean canStart(@NotNull CommandCaller caller, boolean validateChallenges) {
        if (SessionPersistence.isRecoveryFailed()) {
            caller.sendMessage(Component.translatable("katze.game.start.recovery_failed").color(KatzeColor.RED));
            return false;
        }
        if (!GameWorldManager.isReady()) {
            caller.sendMessage(Component.translatable("katze.game.reset.not_ready").color(KatzeColor.RED));
            return false;
        }
        if (GameEntryService.get().isRoutingEnabled() && !GameEntryService.get().policiesCompatible()) {
            caller.sendMessage(Component.translatable("katze.game.challenge.incompatible").color(KatzeColor.RED));
            return false;
        }
        if (ChallengeManager.getActiveChallenges().isEmpty()) {
            caller.sendMessage(Component.translatable("katze.game.start.no_challenge").color(KatzeColor.RED));
            return false;
        }
        if (ChallengeManager.isGameStarted()) {
            caller.sendMessage(Component.translatable("katze.game.start.already_started").color(KatzeColor.RED));
            return false;
        }
        Collection<? extends Player> online = Bukkit.getOnlinePlayers();
        if (!online.isEmpty() && online.stream().allMatch(player -> SpectatorManager.isSpectator(player.getUniqueId()))) {
            caller.sendMessage(Component.translatable("katze.game.start.everyone_spectating").color(KatzeColor.RED));
            return false;
        }
        if (validateChallenges) for (Challenge challenge : ChallengeManager.getActiveChallenges()) {
            Component error = challenge.getStartError();
            if (error != null) {
                caller.sendMessage(error.color(KatzeColor.RED));
                return false;
            }
        }
        return true;
    }

    private void start(@NotNull CommandCaller caller) {
        prepare(caller, () -> SeedGenerator.prepare(() -> startPrepared(caller),
                reason -> caller.sendMessage(Component.text(reason).color(KatzeColor.RED))));
    }

    private static void startPrepared(@NotNull CommandCaller caller) {
        if (!canStart(caller, true)) return;

        GameLifecycleManager.startGame();
        if (!ChallengeManager.startActiveChallenges()) {
            GameLifecycleManager.resetGame();
            String reason = ChallengeManager.getLastStartError();
            caller.sendMessage(reason == null ? Component.translatable("katze.game.start.failed").color(KatzeColor.RED) : Component.text(reason).color(KatzeColor.RED));
            return;
        }
        if (GameEntryService.get().isRoutingEnabled()) GameEntryService.get().completeRoundStart();
        else if (KatzeGames.getTimer().getMode() != GameTimer.Mode.DISABLED) KatzeGames.getTimer().start();
        SessionPersistence.checkpoint();
        caller.sendMessage(Component.translatable("katze.game.start.success").color(KatzeColor.LIME));
    }

    @Override
    public List<String> tabComplete(CommandCaller caller, String[] args) {
        return List.of();
    }
}
