package gg.itzkatze.katze;

import gg.itzkatze.katze.achievements.AchievementGameplayListener;
import gg.itzkatze.katze.achievements.AchievementSampler;
import gg.itzkatze.katze.achievements.AchievementService;
import gg.itzkatze.katze.bossbar.BossbarManager;
import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeManager;
import gg.itzkatze.katze.challenges.ChallengeRegistry;
import gg.itzkatze.katze.chat.LevelChat;
import gg.itzkatze.katze.chat.TeamChatManager;
import gg.itzkatze.katze.commands.framework.CommandHandler;
import gg.itzkatze.katze.commands.framework.CommandVisibilityListener;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.configuration.SettingsFile;
import gg.itzkatze.katze.game.GameLifecycleManager;
import gg.itzkatze.katze.game.entry.GameEntryService;
import gg.itzkatze.katze.game.entry.LimboListener;
import gg.itzkatze.katze.lobby.blackjack.BlackjackGUI;
import gg.itzkatze.katze.lobby.coinflip.CoinflipGUI;
import gg.itzkatze.katze.lobby.coinflip.CoinflipManager;
import gg.itzkatze.katze.player.KatzePlayer;
import org.bukkit.Location;
import gg.itzkatze.katze.game.GameTimer;
import gg.itzkatze.katze.game.GameWorldListener;
import gg.itzkatze.katze.game.GameWorldManager;
import gg.itzkatze.katze.game.GlobalGameplayListener;
import gg.itzkatze.katze.game.KatzeTimer;
import gg.itzkatze.katze.game.LimboBiomes;
import gg.itzkatze.katze.game.PauseManager;
import gg.itzkatze.katze.game.SessionPersistence;
import gg.itzkatze.katze.game.TaskManager;
import gg.itzkatze.katze.game.TimerRegistry;
import gg.itzkatze.katze.game.seed.SeedGenerator;
import gg.itzkatze.katze.gui.GUIListener;
import gg.itzkatze.katze.gui.sign.SignInput;
import gg.itzkatze.katze.level.LevelStore;
import gg.itzkatze.katze.level.LevelUpNotice;
import gg.itzkatze.katze.level.PlaytimeXp;
import gg.itzkatze.katze.level.XpDigest;
import gg.itzkatze.katze.lobby.LobbyExperienceBar;
import gg.itzkatze.katze.lobby.LobbyManager;
import gg.itzkatze.katze.lobby.PointsSidebar;
import gg.itzkatze.katze.lobby.cosmetics.ClientModHint;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticStore;
import gg.itzkatze.katze.lobby.cosmetics.MusicChannel;
import gg.itzkatze.katze.lobby.cosmetics.MusicManager;
import gg.itzkatze.katze.lobby.cosmetics.cases.CaseFireworkGuard;
import gg.itzkatze.katze.lobby.cosmetics.cases.CaseRollGui;
import gg.itzkatze.katze.lobby.jumpandrun.EventBlock;
import gg.itzkatze.katze.player.AfkTracker;
import gg.itzkatze.katze.player.data.PlayerDataStore;
import gg.itzkatze.katze.replay.ReplayService;
import gg.itzkatze.katze.scoreboard.NameTags;
import gg.itzkatze.katze.scoreboard.ScoreboardManager;
import gg.itzkatze.katze.spectator.SpectatorChat;
import gg.itzkatze.katze.spectator.SpectatorListener;
import gg.itzkatze.katze.text.LanguageListener;
import gg.itzkatze.katze.text.ItemLanguageListener;
import gg.itzkatze.katze.text.Texts;
import gg.itzkatze.katze.util.StructureScanner;
import gg.itzkatze.katze.util.PlayerHeadProfiles;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.reflections.Reflections;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

public final class KatzeGames extends JavaPlugin {

    private static final Logger logger = LoggerFactory.getLogger("KatzeGames");
    private static KatzeGames instance;
    private final PauseManager pauseManager = new PauseManager();
    private AchievementSampler achievementSampler;

    public static KatzeGames get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        File settingsFile = new File(getDataDirectory(), "data/settings.json");
        if (!settingsFile.exists()) {
            File parent = settingsFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            saveResource("data/settings.json", false);
        }

        try {
            SettingsFile.loadSettingsFromFile(settingsFile);
        } catch (IOException e) {
            throw new RuntimeException("settings.json File not found", e);
        }
        Texts.load(getFile());
        PlayerHeadProfiles.install(this);
        ReplayService.install(this);
        installTimerEngine();
        PlayerDataStore.load();
        CosmeticStore.load();
        MusicChannel.register(this);
        LevelStore.load();
        AchievementService.load();
        achievementSampler = new AchievementSampler(AchievementService.get());
        getServer().getPluginManager().registerEvents(new AchievementGameplayListener(AchievementService.get(), achievementSampler), this);
        PointsSidebar.install(CosmeticStore.get(), LevelStore.get());
        new LobbyExperienceBar(LevelStore.get()).start(this);
        LevelUpNotice.install(LevelStore.get());

        loopThroughPackage("gg.itzkatze.katze.commands", KatzeCommand.class)
                .forEach(command -> logger.info("Loaded command: {}", command.getId()));
        CommandHandler.install(this);
        getServer().getPluginManager().registerEvents(new CommandVisibilityListener(), this);
        getServer().getPluginManager().registerEvents(new GUIListener(), this);
        getServer().getPluginManager().registerEvents(new LanguageListener(), this);
        getServer().getPluginManager().registerEvents(new ItemLanguageListener(), this);
        getServer().getPluginManager().registerEvents(new SignInput(), this);
        BossbarManager.runTask();
        ScoreboardManager.startUpdater();
        NameTags.start();
        XpDigest.start();

        getServer().getPluginManager().registerEvents(new GameLifecycleManager(), this);
        getServer().getPluginManager().registerEvents(new GlobalGameplayListener(), this);
        getServer().getPluginManager().registerEvents(new LobbyManager(), this);
        getServer().getPluginManager().registerEvents(new CaseFireworkGuard(), this);
        getServer().getPluginManager().registerEvents(new ClientModHint(), this);
        LobbyManager.loadIslands();
        getServer().getPluginManager().registerEvents(new TeamChatManager(), this);
        getServer().getPluginManager().registerEvents(new LevelChat(), this);
        SpectatorListener spectatorListener = new SpectatorListener();
        getServer().getPluginManager().registerEvents(spectatorListener, this);
        getServer().getPluginManager().registerEvents(new SpectatorChat(), this);
        spectatorListener.startViewRefresh();
        getServer().getPluginManager().registerEvents(pauseManager, this);
        pauseManager.startStateWatcher();
        AfkTracker afk = new AfkTracker();
        getServer().getPluginManager().registerEvents(afk, this);
        new PlaytimeXp(afk).start();

        GameWorldManager.loadSavedWorlds();
        ChallengeRegistry.getAllChallenges().forEach(Challenge::prepareAssets);
        SessionPersistence.restore();
        GameWorldManager.initialize();
        ReplayService.get().recoverWorlds();
        LobbyManager.createLobbyIfNeeded();
        Location limboSpawn = LobbyManager.getSpawn();
        if (limboSpawn == null) throw new IllegalStateException("No safe limbo spawn is available");
        LimboListener limbo = new LimboListener(limboSpawn);
        GameEntryService entries = GameEntryService.get();
        entries.setLobbyTransition(player -> {
            GameLifecycleManager.sendToLobby(KatzePlayer.adapt(player));
            limbo.giveCompass(player);
        });
        getServer().getPluginManager().registerEvents(limbo, this);
        entries.setRoutingEnabled(true);
        getServer().getScheduler().runTaskTimer(this, entries::tick, 1L, 1L);
        getServer().getPluginManager().registerEvents(new GameWorldListener(), this);
        getServer().getPluginManager().registerEvents(new LimboBiomes(), this);
        getServer().getPluginManager().registerEvents(new BlackjackGUI(this), this);
        CoinflipManager coinflipManager = new CoinflipManager(this);

        getServer().getPluginManager().registerEvents(coinflipManager, this);
        getServer().getPluginManager().registerEvents(new CoinflipGUI(this), this);
        achievementSampler.start();

        logger.info("Successfully initialized KatzeGames.");
    }

    @Override
    public void onDisable() {
        GameEntryService.get().shutdown();
        PlayerHeadProfiles.shutdown();
        if (ReplayService.get() != null) ReplayService.get().shutdown();
        SeedGenerator.cancel();
        SignInput.closeAll();
        pauseManager.shutdown();
        StructureScanner.clear();
        MusicManager.releaseAll();
        CaseRollGui.finishAllSilently();
        EventBlock.finishAllSilently();
        if (achievementSampler != null) {
            achievementSampler.stop();
            AchievementService.get().retryPending();
        }
        PlayerDataStore.flushInstalled();
        BossbarManager.stopTask();
        SessionPersistence.saveNow();
        ChallengeManager.unloadAllChallenges();
        TaskManager.stopAll();
        try {
            SettingsFile.saveToFile(new File(getDataDirectory(), "data/settings.json"));
        } catch (IOException e) {
            throw new RuntimeException("Failed to save settings to file", e);
        }
        finishFirstStartup();
        Texts.unload();
    }

    private void finishFirstStartup() {
        if (!getConfig().getBoolean("first-startup", true)) return;
        File file = new File(getDataDirectory(), "config.yml");
        try {
            completeFirstStartupConfig(file);
        } catch (IOException | InvalidConfigurationException exception) {
            logger.warn("Could not update first-startup in config.yml.", exception);
        }
    }

    static void completeFirstStartupConfig(File file) throws IOException, InvalidConfigurationException {
        YamlConfiguration current = new YamlConfiguration();
        current.load(file);
        if (!current.getBoolean("first-startup", true)) return;
        current.set("first-startup", false);
        current.save(file);
    }

    public @NotNull File getDataDirectory() {
        return getDataFolder();
    }

    public int getGameDuration() {
        return getConfig().getInt("game-duration", 5400);
    }

    public void releasePause() {
        pauseManager.release();
    }

    public static GameTimer getTimer() {
        return TimerRegistry.getTimer();
    }

    private void installTimerEngine() {
        TimerRegistry.setTimer(new KatzeTimer(getGameDuration(), false));
    }

    public static void broadcast(Component message) {
        Bukkit.getServer().sendMessage(message);
    }

    public static <T> Stream<T> loopThroughPackage(String packageName, Class<T> clazz) {
        Reflections reflections = new Reflections(packageName);
        Set<Class<? extends T>> subTypes = reflections.getSubTypesOf(clazz);

        return subTypes.stream()
                .map(subClass -> {
                    try {
                        return clazz.cast(subClass.getDeclaredConstructor().newInstance());
                    } catch (InstantiationException | IllegalAccessException | NoSuchMethodException |
                             InvocationTargetException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull);
    }
}
