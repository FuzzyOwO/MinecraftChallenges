package gg.itzkatze.katze.scoreboard;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.configuration.GlobalSetting;
import gg.itzkatze.katze.configuration.SettingsManager;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.GameWorldManager;
import gg.itzkatze.katze.game.entry.GameEntryService;
import org.bukkit.World;
import gg.itzkatze.katze.lobby.LobbyManager;
import gg.itzkatze.katze.lobby.PointsSidebar;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.replay.ReplayService;
import gg.itzkatze.katze.replay.ReplaySession;
import gg.itzkatze.katze.text.Texts;
import gg.itzkatze.katze.spectator.SpectatorManager;
import gg.itzkatze.katze.util.KatzeColor;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class ScoreboardManager {

    private static final String SIDEBAR_OBJECTIVE = "challenge_info";
    private static final Map<KatzePlayer, Scoreboard> SCOREBOARDS = new HashMap<>();
    private static final Map<KatzePlayer, Map<Integer, Component>> LAST_LINES = new HashMap<>();
    private static final ScoreboardContent LOBBY_CONTENT = new PointsSidebar();

    enum EntrySidebar { GAME, LOBBY, UNCHANGED }

    static EntrySidebar entrySidebar(GameEntryService entries, UUID id, World world) {
        if (entries.isPlaying(id) || entries.isViewing(id) || (SpectatorManager.isSpectator(id) && !GameWorldManager.isLimbo(world))) return EntrySidebar.GAME;
        return GameWorldManager.isLimbo(world) ? EntrySidebar.LOBBY : EntrySidebar.UNCHANGED;
    }
    public static void startUpdater() {
        Bukkit.getScheduler().runTaskTimer(KatzeGames.get(), ScoreboardManager::updateAll, 20L, 20L);
    }

    public static void updateAll() {
        boolean gameActive = ChallengeManager.isGameStarted()
                && (KatzeGames.getTimer().getMode() == GameTimer.Mode.DISABLED
                    || KatzeGames.getTimer().isRunning());

        SCOREBOARDS.keySet().removeIf(wrapper -> !KatzePlayer.PLAYERS.contains(wrapper));
        LAST_LINES.keySet().removeIf(wrapper -> !KatzePlayer.PLAYERS.contains(wrapper));

        boolean lobbyDue = lobbySidebarDue();
        for (KatzePlayer katzePlayer : KatzePlayer.getOnlinePlayers()) {
            if (renderReplay(katzePlayer)) continue;
            GameEntryService entries = GameEntryService.get();
            if (entries.currentRoundId() != null && katzePlayer.getPlayer() != null) {
                EntrySidebar sidebar = entrySidebar(entries, katzePlayer.getUuid(), katzePlayer.getPlayer().getWorld());
                if (!SettingsManager.isEnabled(GlobalSetting.SHOW_SCOREBOARD)) removeSidebar(katzePlayer);
                else if (sidebar == EntrySidebar.GAME) updateScoreboard(katzePlayer);
                else if (sidebar == EntrySidebar.LOBBY && LobbyManager.isActive()) render(katzePlayer, LOBBY_CONTENT);
                continue;
            }
            boolean retained = ChallengeManager.isGameStarted() && ChallengeManager.getActiveChallenges().stream()
                    .anyMatch(challenge -> challenge.showScoreboard(katzePlayer));
            boolean shouldHaveScoreboard = retained || katzePlayer.isParticipating() && gameActive;
            boolean showScoreboard = SettingsManager.isEnabled(GlobalSetting.SHOW_SCOREBOARD);

            if (shouldHaveScoreboard && showScoreboard) {
                updateScoreboard(katzePlayer);
            } else if (lobbyDue) {
                render(katzePlayer, LOBBY_CONTENT);
            } else if (SCOREBOARDS.containsKey(katzePlayer)) {
                removeSidebar(katzePlayer);
            }
        }
    }

    public static void refreshLobby(@NotNull KatzePlayer player) {
        if (renderReplay(player)) return;
        if (player.getPlayer() == null) return;
        GameEntryService entries = GameEntryService.get();
        if (entries.currentRoundId() != null) {
            if (!LobbyManager.isActive() || !SettingsManager.isEnabled(GlobalSetting.SHOW_SCOREBOARD)
                    || entrySidebar(entries, player.getUuid(), player.getPlayer().getWorld()) != EntrySidebar.LOBBY) return;
        } else if (!lobbySidebarDue()) return;

        render(player, LOBBY_CONTENT);
    }

    static boolean lobbySidebarDue() {
        return LobbyManager.isActive() && !ChallengeManager.isGameStarted() && SettingsManager.isEnabled(GlobalSetting.SHOW_SCOREBOARD);
    }

    public static Scoreboard getOrCreateScoreboard(KatzePlayer player) {
        return SCOREBOARDS.computeIfAbsent(player, p -> Bukkit.getScoreboardManager().getNewScoreboard());
    }

    public static @Nullable Scoreboard findScoreboard(KatzePlayer player) {
        return SCOREBOARDS.get(player);
    }

    public static void updateScoreboard(KatzePlayer player) {
        if (renderReplay(player)) return;
        Set<Challenge> activeChallenges = ChallengeManager.getActiveChallenges();
        if (activeChallenges.isEmpty()) return;

        // Find the challenge with the highest priority
        Challenge highestPriorityChallenge = activeChallenges.stream()
                .filter(c -> c.getScoreboardContent() != null)
                .max(Comparator.comparingInt(c -> c.getScoreboardContent().getPriority()))
                .orElse(null);
        if (highestPriorityChallenge == null) {
            removeSidebar(player);
            return;
        }

        ScoreboardContent content = highestPriorityChallenge.getScoreboardContent();
        if (content == null) return;

        render(player, content);
    }

    private static boolean renderReplay(KatzePlayer player) {
        ReplaySession replay = ReplayService.get() == null ? null : ReplayService.get().session(player.getUuid());
        if (replay == null || player.getPlayer() == null) return false;
        if (SettingsManager.isEnabled(GlobalSetting.SHOW_SCOREBOARD)) render(player, replay.scoreboard());
        else removeSidebar(player);
        return true;
    }

    private static void render(@NotNull KatzePlayer player, @NotNull ScoreboardContent content) {
        Component[] lines = content.getLines(player);
        if (lines.length == 0) {
            removeSidebar(player);
            return;
        }
        Scoreboard scoreboard = getOrCreateScoreboard(player);

        Component title = Texts.render(styleTitle(content.getTitle()), player.getPlayer());
        Objective obj = scoreboard.getObjective(SIDEBAR_OBJECTIVE);
        if (obj == null) {
            obj = scoreboard.registerNewObjective(SIDEBAR_OBJECTIVE, Criteria.DUMMY, title);
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        } else if (!title.equals(obj.displayName())) {
            obj.displayName(title);
        }

        Map<Integer, Component> last = LAST_LINES.computeIfAbsent(player, p -> new HashMap<>());
        Map<Integer, Component> newLines = new HashMap<>();
        Map<Integer, Component> values = new HashMap<>();

        // Get lines from the challenge's scoreboard content

        // Add lines from top to bottom (scoreboard shows from bottom to top)
        int lineNumber = 15;
        int pageSize = 13;
        int pages = Math.max(1, (lines.length + pageSize - 1) / pageSize);
        int start = Math.floorMod(System.currentTimeMillis() / 5000, pages) * pageSize;
        for (int i = start; i < Math.min(lines.length, start + pageSize) && lineNumber > 2; i++) {
            if (lines[i] != null && !lines[i].equals(Component.empty())) {
                Integer value = content.getLineValue(player, i);
                if (value != null) values.put(lineNumber, Component.text(value).color(content.getLineValueColor(player, i)));
                newLines.put(lineNumber--, Texts.render(lines[i], player.getPlayer()));
            }
        }
        newLines.put(lineNumber--, Component.text("―――――――", NamedTextColor.DARK_GRAY));
        newLines.put(lineNumber, Component.text("▸ ", NamedTextColor.WHITE).append(Component.text("KatzeGames", NamedTextColor.GOLD, TextDecoration.BOLD)));

        // Remove old lines that are no longer present
        for (Map.Entry<Integer, Component> entry : last.entrySet()) {
            if (!newLines.containsKey(entry.getKey())) {
                scoreboard.resetScores(lineKey(entry.getKey()));
            }
        }

        // Add new lines
        for (Map.Entry<Integer, Component> entry : newLines.entrySet()) {
            Score score = obj.getScore(lineKey(entry.getKey()));
            score.customName(styleLine(entry.getValue()));
            score.numberFormat(values.containsKey(entry.getKey()) ? NumberFormat.fixed(values.get(entry.getKey())) : NumberFormat.blank());
            score.setScore(entry.getKey());
        }

        LAST_LINES.put(player, newLines);

        if (player.getPlayer().getScoreboard() != scoreboard) {
            player.getPlayer().setScoreboard(scoreboard);
        }
    }

    public static void removeSidebar(KatzePlayer player) {
        LAST_LINES.remove(player);
        Scoreboard scoreboard = SCOREBOARDS.get(player);
        if (scoreboard == null) return;

        Objective sidebar = scoreboard.getObjective(SIDEBAR_OBJECTIVE);
        if (sidebar != null) {
            sidebar.unregister();
        }
    }

    private static Component styleTitle(Component title) {
        return title.colorIfAbsent(KatzeColor.GOLD)
                .decorate(TextDecoration.BOLD);
    }

    private static Component styleLine(Component line) {
        return line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static String lineKey(int lineNumber) {
        return "line_" + lineNumber;
    }
}




