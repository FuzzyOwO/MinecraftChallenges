package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.game.entry.EntryReason;
import gg.itzkatze.katze.game.entry.EntryResult;
import gg.itzkatze.katze.game.entry.GameEntryService;
import gg.itzkatze.katze.game.entry.LeaveReason;
import gg.itzkatze.katze.game.entry.SavedGamePlayerState;
import gg.itzkatze.katze.level.LevelStore;
import gg.itzkatze.katze.luckyjump.arena.ArenaCatalog;
import gg.itzkatze.katze.luckyjump.arena.ArenaDefinition;
import gg.itzkatze.katze.luckyjump.course.CourseAssets;
import gg.itzkatze.katze.luckyjump.course.CoursePlan;
import gg.itzkatze.katze.luckyjump.course.CoursePlanner;
import gg.itzkatze.katze.luckyjump.course.ExampleAssets;
import gg.itzkatze.katze.luckyjump.course.ModuleDefinition;
import gg.itzkatze.katze.luckyjump.loot.DeathLootPlacement;
import gg.itzkatze.katze.luckyjump.loot.DeathLootStore;
import gg.itzkatze.katze.luckyjump.loot.LuckyJumpLoot;
import gg.itzkatze.katze.luckyjump.loot.FinisherItems;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import gg.itzkatze.katze.luckyjump.loot.LuckyDropContext;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrop;
import gg.itzkatze.katze.luckyjump.loot.LuckyDrops;
import gg.itzkatze.katze.luckyjump.loot.LuckyMobListener;
import gg.itzkatze.katze.luckyjump.loot.RandomLuckyBlocks;
import gg.itzkatze.katze.luckyjump.loot.legacy.OverpoweredLuckyDrops;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyItemEffects;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyBlockRecipes;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyBlockResourcePacks;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyPackSource;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpWorlds;
import gg.itzkatze.katze.player.KatzePlayer;
import gg.itzkatze.katze.team.KatzeTeam;
import gg.itzkatze.katze.text.ItemTranslations;
import gg.itzkatze.katze.text.TextArg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

final class LuckyJumpGame {

    final LuckyJump challenge;
    final LuckyJumpWorlds worlds = new LuckyJumpWorlds();
    private final LuckyJumpBeaconBeam beaconBeam = new LuckyJumpBeaconBeam();
    final LuckyMobListener mobs = new LuckyMobListener();
    private final RoundLoot normalLoot = new RoundLoot(LuckyJumpLoot.create(mobs), null, "", LegacyItemEffects.Definitions.EMPTY, null,
            LegacyBlockRecipes.Book.EMPTY, Map.of(), null);
    RoundLoot roundLoot;
    private final Map<ArchiveKey, CachedArchive> legacyArchives = new ConcurrentHashMap<>();
    private volatile PreparedLoot preparedLoot;
    final LuckyJumpResults results = new LuckyJumpResults();
    final LuckyJumpCombatOperations combatOperations = new LuckyJumpCombatOperations(this);
    final Map<UUID, Integer> protection = new HashMap<>();
    final Map<UUID, Location> authorized = new HashMap<>();
    final Map<UUID, Integer> initialSpawns = new HashMap<>();
    final Set<Integer> reserved = new HashSet<>();
    final Set<UUID> pendingRespawn = new LinkedHashSet<>();
    final Map<UUID, RespawnOperation> respawnOperations = new LinkedHashMap<>();
    final Set<UUID> recoveryTokens = new HashSet<>();
    final Set<UUID> combatPositioned = new HashSet<>();
    final Map<UUID, UUID> pendingRecovery = new LinkedHashMap<>();
    final Map<UUID, FinisherOperation> finisherOperations = new LinkedHashMap<>();
    final FinisherItems finisherItems = LuckyJumpLoot.finishers();
    final Set<DeathLootPlacement.BlockPosition> lootReservations = new HashSet<>();
    final Map<UUID, PendingLoot> pendingLoot = new LinkedHashMap<>();
    final Random random = new Random();
    private final PriorityQueue<DelayedDrop> delayedDrops = new PriorityQueue<>(Comparator.comparingLong(DelayedDrop::dueTick).thenComparingLong(DelayedDrop::order));
    private long dropTick;
    private long dropOrder;
    LuckyJumpSnapshot loadedSnapshot;
    List<LuckyJumpMatch.RosterEntry> preparedRoster;
    LuckyJumpMatch match;
    CoursePlan course;
    ArenaDefinition arena;
    DeathLootStore deathLoot;
    LuckyBlockService blocks;
    final BlockMutationTracker mutations = new BlockMutationTracker(worlds::withinBounds,
            block -> this.blocks != null && this.blocks.isProtected(block), worlds::samePlayArea);
    LuckyJumpRaceListener raceListener;
    BukkitTask ticker;
    boolean preparing;
    boolean transitioning;
    boolean arenaChunksRequested;

    LuckyJumpGame(LuckyJump challenge) {this.challenge = challenge;}

    private static boolean same(Block block, ModuleDefinition.Point point) {return block.getX() == point.x() && block.getY() == point.y() && block.getZ() == point.z();}

    static void saveRequested() {gg.itzkatze.katze.game.SessionPersistence.requestSave();}

    static boolean skippedCheckpoint(LuckyJumpParticipant participant, int ordinal) {
        return participant != null && !participant.finished() && !participant.forfeited() && ordinal > participant.checkpoints() + 1;
    }

    List<LuckyJumpMatch.RosterEntry> roster() {
        return KatzePlayer.getOnlinePlayers().stream().filter(KatzePlayer::isParticipating)
                .sorted(Comparator.comparing(p -> p.getUuid().toString())).map(p -> {
                    KatzeTeam team = p.getTeam();
                    return new LuckyJumpMatch.RosterEntry(p.getUuid(), p.getName(), team == null ? p.getUuid().toString() : "team-" + team.getId());
                }).toList();
    }

    Component preflight() {
        try {
            List<LuckyJumpMatch.RosterEntry> roster = roster();
            if (roster.stream().map(LuckyJumpMatch.RosterEntry::sideId).distinct().count() < 2) return Component.translatable("katze.luckyjump.error.sides");
            CourseAssets assets = CourseAssets.load(ExampleAssets.moduleRoot(KatzeGames.get().getDataDirectory().toPath()));
            CoursePlan candidate = CoursePlanner.plan(LuckyJumpSettings.courseDefinition(challenge.settings), assets.pools(), random);
            ArenaDefinition selected = ArenaCatalog.development();
            LuckyJumpWorlds.validate(candidate, roster.size(), selected);
            try {
                String selectedPack = LuckyJumpSettings.lootPack(challenge.settings).archive();
                var mode = LuckyJumpSettings.lootMode(challenge.settings);
                var prepared = preparedLoot;
                roundLoot = prepared != null && prepared.mode() == mode && prepared.archive().equals(selectedPack)
                        ? prepared.loot() : loadRoundLoot(mode, selectedPack.isEmpty() ? null : selectedPack);
            } catch (IOException exception) {
                KatzeGames.get().getLogger().warning("LuckyJump overpowered loot: " + exception.getMessage());
                return Component.translatable("katze.luckyjump.error.overpowered_loot");
            }
            course = candidate;
            arena = selected;
            preparedRoster = List.copyOf(roster);
            return null;
        } catch (IOException | RuntimeException exception) {
            KatzeGames.get().getLogger().warning("LuckyJump preflight: " + exception.getMessage());
            return Component.translatable("katze.luckyjump.error.assets");
        }
    }

    CompletableFuture<Component> prepareStart() {
        var mode = LuckyJumpSettings.lootMode(challenge.settings);
        preparedLoot = null;
        if (mode == LuckyJumpSettings.LootMode.NORMAL) return CompletableFuture.completedFuture(null);
        String archive = LuckyJumpSettings.lootPack(challenge.settings).archive();
        var plugin = KatzeGames.get();
        // Compilation reads pack files and registry data. World and inventory changes run only when a drop is applied.
        return CompletableFuture.supplyAsync(() -> {
            try {
                preparedLoot = new PreparedLoot(mode, archive, loadRoundLoot(mode, archive.isEmpty() ? null : archive));
                return null;
            } catch (IOException exception) {
                plugin.getLogger().warning("LuckyJump overpowered loot: " + exception.getMessage());
                return Component.translatable("katze.luckyjump.error.overpowered_loot");
            }
        }, task -> Bukkit.getScheduler().runTaskAsynchronously(plugin, task));
    }

    RoundLoot loadRoundLoot(LuckyJumpSettings.LootMode mode, String archive) throws IOException {
        return loadRoundLoot(mode, archive, null);
    }

    RoundLoot loadRoundLoot(LuckyJumpSettings.LootMode mode, String archive, List<String> savedArchives) throws IOException {
        if (mode == LuckyJumpSettings.LootMode.NORMAL) return normalLoot;
        if (LuckyJumpSettings.PackChoice.RANDOM.equals(archive)) return loadRandomLoot(savedArchives);
        var data = KatzeGames.get().getDataDirectory().toPath();
        if (archive == null) {
            var available = LegacyPackSource.archives(data);
            if (available.size() > 1) throw new IOException("Multiple Lucky Block archives installed; select one or use Random per block");
            archive = available.isEmpty() ? "" : available.getFirst();
        }
        var loaded = loadArchive(data, archive, challenge.pack.configuredModels(archive));
        return new RoundLoot(loaded.drops(), loaded.fingerprint(), loaded.archive(), loaded.effects(), loaded.previousFingerprint(),
                loaded.blockRecipes(), loaded.wishes(), null);
    }

    private RoundLoot loadRandomLoot(List<String> savedArchives) throws IOException {
        var data = KatzeGames.get().getDataDirectory().toPath();
        var installed = LegacyPackSource.archives(data);
        List<String> candidates = savedArchives == null ? installed : savedArchives;
        if (new HashSet<>(candidates).size() != candidates.size() || !installed.containsAll(candidates)) {
            throw new IOException("A legacy archive is missing from the saved random LuckyJump round");
        }
        var art = challenge.pack.randomArt();
        var variants = new ArrayList<RandomLuckyBlocks.Variant>();
        var effects = new ArrayList<LegacyItemEffects.Definitions>();
        var recipes = new LinkedHashMap<String, LegacyBlockRecipes.Book>();
        var wishes = new HashMap<UUID, Consumer<LuckyDropContext>>();
        var fingerprints = new ArrayList<String>();
        for (String candidate : candidates) {
            OverpoweredLuckyDrops.Loaded loaded;
            try {loaded = loadArchive(data, candidate, art.models(candidate));}
            catch (IOException | RuntimeException exception) {
                if (savedArchives != null) throw new IOException("Cannot load saved LuckyJump archive " + candidate, exception);
                KatzeGames.get().getLogger().warning("LuckyJump random pack skipped " + candidate + ": " + exception.getMessage());
                continue;
            }
            variants.add(new RandomLuckyBlocks.Variant(candidate, loaded.drops(), art.blockModel(candidate)));
            effects.add(loaded.effects());
            recipes.put(LegacyBlockResourcePacks.mixedNamespace(candidate), loaded.blockRecipes());
            wishes.putAll(loaded.wishes());
            fingerprints.add(candidate + "\n" + loaded.fingerprint());
        }
        if (variants.isEmpty()) throw new IOException("No compatible archives for random LuckyJump blocks");
        String fingerprint = UUID.nameUUIDFromBytes(String.join("\n", fingerprints).getBytes(StandardCharsets.UTF_8)).toString();
        return new RoundLoot(variants.getFirst().drops(), fingerprint, LuckyJumpSettings.PackChoice.RANDOM,
                LegacyItemEffects.Definitions.combine(effects), null, LegacyBlockRecipes.Book.combine(recipes), Map.copyOf(wishes),
                new RandomLuckyBlocks(variants));
    }

    private OverpoweredLuckyDrops.Loaded loadArchive(Path data, String archive, LegacyBlockResourcePacks.Models models) throws IOException {
        if (!archive.isEmpty() && !LegacyPackSource.isArchiveName(archive)) throw new IOException("Invalid Lucky Block archive name");
        Path folder = data.resolve(LegacyPackSource.DIRECTORY);
        var key = new ArchiveKey(archive, models.namespace());
        // The loose layout has independently editable dependencies, so it is always read afresh.
        if (!archive.isEmpty()) {
            var source = stamp(folder.resolve(archive));
            var base = stamp(folder.resolve("legacy-base/lucky-block-forge-1.8.9-2.0.jar"));
            var previous = legacyArchives.get(key);
            if (previous != null && Objects.equals(previous.source(), source) && Objects.equals(previous.base(), base)
                    && previous.models().equals(models)) return previous.loaded();
            var loaded = OverpoweredLuckyDrops.load(data, archive, name -> models);
            legacyArchives.put(key, new CachedArchive(source, base, models, loaded));
            reportLegacyIssues(folder, loaded);
            return loaded;
        }
        var loaded = OverpoweredLuckyDrops.load(data, archive, name -> models);
        reportLegacyIssues(folder, loaded);
        return loaded;
    }

    private static FileStamp stamp(Path file) throws IOException {
        try {
            var attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return new FileStamp(attributes.lastModifiedTime(), attributes.size());
        } catch (java.nio.file.NoSuchFileException missing) {
            return null;
        }
    }

    private static void reportLegacyIssues(Path folder, OverpoweredLuckyDrops.Loaded loaded) {
        if (loaded.diagnostics().isEmpty() && loaded.effects().diagnostics().isEmpty()) return;
        String archive = loaded.archive().isEmpty() ? "drops.txt" : loaded.archive();
        String summary = "LuckyJump " + archive + " imported " + loaded.drops().entries().size() + " outcomes, adapted "
                + loaded.adapted() + ", and skipped " + loaded.skipped();
        Path report = folder.resolve("import-reports").resolve(archive + ".txt");
        try {
            Files.createDirectories(report.getParent());
            var lines = new ArrayList<String>();
            lines.add(summary);
            lines.addAll(loaded.diagnostics());
            lines.addAll(loaded.effects().diagnostics());
            Files.write(report, lines);
            KatzeGames.get().getLogger().info(summary + ". Details in " + report);
        } catch (IOException exception) {
            KatzeGames.get().getLogger().warning(summary + ". Could not write import report: " + exception.getMessage());
        }
    }

    private record ArchiveKey(String archive, String namespace) {}
    private record PreparedLoot(LuckyJumpSettings.LootMode mode, String archive, RoundLoot loot) {}
    private record FileStamp(FileTime modified, long size) {}
    private record CachedArchive(FileStamp source, FileStamp base, LegacyBlockResourcePacks.Models models, OverpoweredLuckyDrops.Loaded loaded) {}

    LuckyDropContext wellDropContext(Player player, Location origin) {
        UUID round = match.roundId();
        return new LuckyDropContext(round, player, origin, random, mutations, (ticks, task) -> scheduleDrop(round, ticks, task), block -> {
            if (match != null && round.equals(match.roundId()) && blocks != null) blocks.registerSpawned(block);
        });
    }

    void enable() {if (ticker == null) ticker = Bukkit.getScheduler().runTaskTimer(KatzeGames.get(), this::tick, 1, 1);}

    void disable() {
        if (ticker != null) ticker.cancel();
        ticker = null;
        beaconBeam.remove();
        mutations.clearDisplays();
        delayedDrops.clear();
        worlds.cancel();
    }

    void start() {
        UUID round = Objects.requireNonNull(GameEntryService.get().currentRoundId(), "Missing shared round");
        List<LuckyJumpMatch.RosterEntry> roster = Objects.requireNonNull(preparedRoster, "Missing preflight roster");
        Set<UUID> frozenIds = GameEntryService.get().snapshot().participants();
        Set<UUID> preparedIds = new HashSet<>(roster.stream().map(LuckyJumpMatch.RosterEntry::playerId).toList());
        if (!preparedIds.equals(frozenIds)) throw new IllegalStateException("LuckyJump roster changed after preflight");
        match = new LuckyJumpMatch(round, roster, course.checkpoints().size());
        arenaChunksRequested = false;
        preparing = true;
        deathLoot = new DeathLootStore();
        mutations.reset();
        blocks = new LuckyBlockService(
                round, Objects.requireNonNull(roundLoot, "Missing preflight loot").drops(), deathLoot, mutations, random,
                (id, failure) -> KatzeGames.get().getLogger().warning("LuckyJump drop " + id + " in " + round + ": " + failure),
                (ticks, task) -> scheduleDrop(round, ticks, task), roundLoot.mixed(), worlds::coursePosition
        );
        initialSpawns.clear();
        protection.clear();
        pendingRespawn.clear();
        respawnOperations.clear();
        pendingLoot.clear();
        pendingRecovery.clear();
        combatPositioned.clear();
        recoveryTokens.clear();
        finisherOperations.clear();
        List<UUID> ids = roster.stream().map(LuckyJumpMatch.RosterEntry::playerId).toList();
        for (int i = 0; i < ids.size(); i++) initialSpawns.put(ids.get(i), i);
        worlds.prepare(
                round, course, ids, arena, () -> {
                    if (match == null || !round.equals(match.roundId())) return;
                    for (UUID id : ids)
                        for (ModuleDefinition.Point point : course.luckyBlocks()) {
                            ModuleDefinition.Point actual = worlds.lanePoint(id, point);
                            blocks.registerOriginal(worlds.lane(id).getBlockAt(actual.x(), actual.y(), actual.z()));
                        }
                    match.ready();
                    preparing = false;
                    GameEntryService.get().completeRoundStart();
                }, failure -> {
                    preparing = true;
                    KatzeGames.get().getLogger().severe("LuckyJump world preparation failed: " + failure.getMessage());
                    KatzeGames.broadcast(Component.translatable("katze.luckyjump.error.assets"));
                }
        );
        saveRequested();
    }

    void scheduleDrop(UUID round, long ticks, Runnable task) {
        if (match == null || !round.equals(match.roundId()) || !worlds.ready() || match.phase() == LuckyJumpMatch.Phase.RESULTS) return;
        delayedDrops.add(new DelayedDrop(dropTick + ticks, dropOrder++, task));
    }

    private void tickDelayedDrops() {
        dropTick++;
        boolean changed = false;
        while (!delayedDrops.isEmpty() && delayedDrops.peek().dueTick() <= dropTick) {
            changed = true;
            try {delayedDrops.remove().task().run();} catch (RuntimeException failure) {
                KatzeGames.get().getLogger().warning("LuckyJump delayed drop in " + match.roundId() + ": " + failure);
            }
        }
        if (changed) saveRequested();
    }

    boolean running() {return match != null && KatzeGames.getTimer().isRunning();}

    boolean race() {return match != null && (match.phase() == LuckyJumpMatch.Phase.RACING || match.phase() == LuckyJumpMatch.Phase.FINISH_COUNTDOWN);}

    boolean combat() {return match != null && match.phase() == LuckyJumpMatch.Phase.COMBAT;}

    boolean participant(Player player) {
        return match != null && match.participant(player.getUniqueId()) != null && GameEntryService
                .get()
                .isPlaying(player.getUniqueId());
    }

    boolean canInteract(Player player) {
        LuckyJumpParticipant participant = match == null ? null : match.participant(player.getUniqueId());
        return participant(player) && !transitioning && !pendingRespawn.contains(player.getUniqueId())
                && participant != null;
    }

    boolean finished(Player player) {
        LuckyJumpParticipant participant = match == null ? null : match.participant(player.getUniqueId());
        return participant != null && participant.finished();
    }

    boolean racing(Player player) {return race() && participant(player) && worlds.lane(player.getUniqueId()) == player.getWorld();}

    boolean combatant(Player player) {return combat() && participant(player) && worlds.arenaWorld() == player.getWorld();}

    void tick() {
        if (match == null || !running()) return;
        if (worlds.ready() && !transitioning && match.phase() != LuckyJumpMatch.Phase.RESULTS) {
            tickDelayedDrops();
            if (roundLoot.packFingerprint() != null) challenge.legacyItems.tick(Bukkit.getOnlinePlayers());
        }
        deliverPendingFinishers();
        LuckyJumpMatch.Phase previous = match.phase();
        match.tick(!transitioning);
        if (race() && !arenaChunksRequested && match.remainingCombatTicks() <= LuckyJumpMatch.FINISH_TICKS) {
            arenaChunksRequested = true;
            worlds.prepareArenaChunks();
        }
        if (previous != LuckyJumpMatch.Phase.COMBAT && combat()) beginCombat();
        if (race()) processRaceRecoveries();
        if (combat()) {
            if (transitioning) {
                advanceCombatTransition();
                placePendingLoot();
                if (transitioning) return;
            }
            protection.replaceAll((id, ticks) -> ticks - 1);
            protection.values().removeIf(ticks -> ticks <= 0);
            processRespawns();
            placePendingLoot();
            updateFinale();
            if ((match.remainingBattleTicks() == 0 || pendingLoot.isEmpty() && recoveryTokens.isEmpty()) && match.finishResults()) {
                delayedDrops.clear();
                challenge.legacyItems.clear();
                results.emit(match);
                saveRequested();
            }
        }
    }

    private void updateFinale() {
        int remaining = match.remainingBattleTicks();
        if (remaining > 1200) return;
        Location center = LuckyJumpWorlds.location(worlds.arenaWorld(), arena.origin().add(arena.beacon()));
        Block floor = center.getBlock().getRelative(0, -1, 0);
        if (floor.getType() != Material.BEACON) {
            mutations.forget(floor);
            floor.setType(Material.BEACON, false);
        }
        int seconds = (remaining + 19) / 20;
        beaconBeam.show(center, LuckyJumpFinale.glass(seconds, LuckyJumpMatch.BATTLE_TICKS - remaining));
        if (remaining > 0 && remaining % 20 == 0 && LuckyJumpFinale.shouldAnnounce(seconds)) {
            KatzeGames.broadcast(Component.translatable("katze.luckyjump.finale.countdown", TextArg.number("seconds", seconds)));
        }
        if (remaining == 0 && match.evaluateOutcome().status() == LuckyJumpMatch.Outcome.Status.ONGOING) {
            UUID nearest = LuckyJumpFinale.nearest(match.participants().stream().filter(LuckyJumpParticipant::alive)
                    .map(participant -> Bukkit.getPlayer(participant.playerId()))
                    .filter(player -> player != null && player.isOnline() && !player.isDead() && player.getWorld().equals(worlds.arenaWorld()))
                    .map(player -> new LuckyJumpFinale.Candidate(player.getUniqueId(), player.getLocation().distanceSquared(center))).toList());
            if (match.resolveTimeout(nearest)) saveRequested();
        }
    }

    void plate(Player player, Block block) {
        UUID id = player.getUniqueId();
        for (int i = 0; i < course.checkpoints().size(); i++) {
            ModuleDefinition.Point point = course.checkpoints().get(i);
            if (same(block, worlds.lanePoint(id, point))) {
                if (match.checkpoint(id, i + 1)) {
                    LevelStore.get().grant(player, 10);
                    KatzePlayer.adapt(player).sendMessage(Component.translatable("katze.luckyjump.checkpoint.reached", TextArg.number("number", i + 1)));
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    saveRequested();
                } else if (skippedCheckpoint(match.participant(id), i + 1)) {
                    KatzePlayer.adapt(player).sendMessage(Component.translatable("katze.luckyjump.checkpoint.missing"));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                }
                return;
            }
        }
        for (ModuleDefinition.Point point : course.finishes())
            if (same(block, worlds.lanePoint(id, point))) {
                LuckyJumpParticipant participant = match.participant(id);
                if (participant != null && !participant.finished() && participant.checkpoints() < match.checkpointCount()) {
                    KatzePlayer.adapt(player).sendMessage(Component.translatable("katze.luckyjump.checkpoint.missing"));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    return;
                }
                if (!match.finish(id)) return;
                LevelStore.get().grant(player, 10);
                KatzePlayer.adapt(player).sendMessage(Component.translatable("katze.luckyjump.finish.personal"));
                KatzeGames.broadcast(Component.translatable("katze.luckyjump.finish.broadcast", TextArg.component("player", LuckyJumpColors.name(participant))));
                ItemStack reward = finisherItems.choose(random);
                finisherOperations.put(id, new FinisherOperation(Base64.getEncoder().encodeToString(reward.serializeAsBytes()), false));
                gg.itzkatze.katze.game.SessionPersistence.saveNow();
                deliverFinisher(player);
                return;
            }
    }

    void deliverPendingFinishers() {
        for (UUID id : List.copyOf(finisherOperations.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && GameEntryService.get().isPlaying(id) && !player.isDead()) deliverFinisher(player);
        }
    }

    void deliverFinisher(Player player) {
        UUID id = player.getUniqueId();
        FinisherOperation operation = finisherOperations.get(id);
        if (operation == null || !match.pendingFinisherRewards().contains(id)) return;
        if (!operation.delivered()) {
            ItemStack reward = ItemTranslations.localize(ItemStack.deserializeBytes(Base64.getDecoder().decode(operation.encodedItem())), player);
            player.getInventory().addItem(reward).values().forEach(item -> player.getWorld().dropItem(player.getLocation(), item));
            KatzePlayer.adapt(player).sendMessage(Component.translatable("katze.luckyjump.finish.item", TextArg.component("item", reward.displayName())));
            finisherOperations.put(id, new FinisherOperation(operation.encodedItem(), true));
            gg.itzkatze.katze.game.SessionPersistence.saveNow();
        }
        match.acknowledgeFinisherReward(id);
        finisherOperations.remove(id);
        saveRequested();
    }

    ItemStack takePendingFinisher(UUID id) {
        FinisherOperation operation = finisherOperations.remove(id);
        if (operation == null || !match.acknowledgeFinisherReward(id) || operation.delivered()) return null;
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(operation.encodedItem()));
    }

    boolean outside(Player player, Location to) {
        if (to.getWorld() != worlds.lane(player.getUniqueId())) return true;
        int offset = worlds.lanePoint(player.getUniqueId(), new ModuleDefinition.Point(0, 0, 0)).x();
        if (to.getX() < course.minimum().x() + offset - 2 || to.getX() > course.maximum().x() + offset + 3) return true;
        for (CoursePlan.Placement placement : course.placements()) {
            int z = to.getBlockZ() - placement.offset().z();
            if (z >= 0 && z < placement.module().schematic().length()) return to.getY() < placement.offset().y() + placement.module().fallThreshold();
        }
        return to.getBlockZ() < course.minimum().z() - 2 || to.getBlockZ() > course.maximum().z() + 2 || to.getY() < course.minimum().y() - 10;
    }

    void failure(Player player, UUID incident, boolean death) {
        if (!match.raceFailure(player.getUniqueId(), incident)) return;
        if (!death) pendingRecovery.put(player.getUniqueId(), incident);
        saveRequested();
    }

    void processRaceRecoveries() {
        for (Map.Entry<UUID, UUID> pending : Map.copyOf(pendingRecovery).entrySet()) {
            Player player = Bukkit.getPlayer(pending.getKey());
            LuckyJumpParticipant participant = match.participant(pending.getKey());
            if (player == null || participant == null || player.isDead() || !racing(player)) continue;
            Location destination = worlds.checkpoint(pending.getKey(), participant.checkpoints());
            authorized.put(pending.getKey(), destination);
            boolean moved;
            try {moved = player.teleport(destination);} finally {authorized.remove(pending.getKey());}
            if (!moved) continue;
            recover(player);
            pendingRecovery.remove(pending.getKey(), pending.getValue());
            raceListener.completeFailure(pending.getKey(), pending.getValue());
            saveRequested();
        }
    }

    void recover(Player player) {
        player.setFireTicks(0);
        player.setFallDistance(0);
        player.setVelocity(new org.bukkit.util.Vector());
        player.getActivePotionEffects().stream().filter(effect -> effect.getType().getCategory() == PotionEffectTypeCategory.HARMFUL)
                .forEach(effect -> player.removePotionEffect(effect.getType()));
        player.setHealth(Math.min(20, player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        player.setFoodLevel(20);
        player.setSaturation(20);
    }

    void raceRespawn(org.bukkit.event.player.PlayerRespawnEvent event, UUID incident) {
        Player player = event.getPlayer();
        if (race()) event.setRespawnLocation(worlds.checkpoint(player.getUniqueId(), match.participant(player.getUniqueId()).checkpoints()));
        else if (combat()) event.setRespawnLocation(worlds.arenaSpawn(initialSpawns.get(player.getUniqueId())));
    }

    void beginCombat() {
        transitioning = true;
        pendingRecovery.clear();
        combatPositioned.clear();
        advanceCombatTransition();
        saveRequested();
    }

    void advanceCombatTransition() {
        if (!transitioning || !combat()) return;
        for (LuckyJumpParticipant participant : match.participants()) {
            UUID id = participant.playerId();
            if (!participant.alive() || combatPositioned.contains(id) || recoveryTokens.contains(id)) continue;
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                combatOperations.forfeit(id, UUID.randomUUID());
                continue;
            }
            if (player.isDead()) continue;
            if (!GameEntryService.get().isPlaying(id)) {
                if (GameEntryService.get().isViewing(id)) {
                    Location lobby = gg.itzkatze.katze.lobby.LobbyManager.getSpawn();
                    if (lobby != null) authorized.put(id, lobby);
                    try {GameEntryService.get().enterLimbo(player, LeaveReason.LIMBO);} finally {authorized.remove(id);}
                }
                if (GameEntryService.get().rejoin(player) != EntryResult.ENTERED) continue;
            } else {
                player.closeInventory();
                Location destination = worlds.arenaSpawn(initialSpawns.get(id));
                authorized.put(id, destination);
                boolean moved;
                try {moved = player.teleport(destination);} finally {authorized.remove(id);}
                if (!moved) continue;
            }
            recover(player);
            combatPositioned.add(id);
        }
        transitioning = match.participants().stream().anyMatch(participant -> participant.alive() && !combatPositioned.contains(participant.playerId()));
        if (!transitioning) saveRequested();
    }

    void departed(UUID id, LeaveReason reason) {
        if (match == null || reason == LeaveReason.RESET || reason == LeaveReason.SHUTDOWN) return;
        if (race()) match.markReturn(id, UUID.randomUUID());
        else if (combat()) combatOperations.forfeit(id, UUID.randomUUID());
        saveRequested();
    }

    void admitted(UUID id, EntryReason reason) {
        LuckyJumpParticipant participant = match == null ? null : match.participant(id);
        if (participant != null && race() && (reason == EntryReason.REJOIN || reason == EntryReason.RESTORE)) {
            SavedGamePlayerState saved = GameEntryService.get().snapshot().savedStates().get(id);
            if (saved != null && saved.wasDead()) {
                pendingRecovery.remove(id);
                UUID incident = raceListener.snapshotFailures().get(id);
                if (incident != null) raceListener.completeFailure(id, incident);
            }
            if (reason == EntryReason.REJOIN && participant.pendingReturn() != null) match.completeReturn(id, participant.pendingReturn());
        }
        if (combat() && (reason == EntryReason.REJOIN || reason == EntryReason.RESTORE) && recoveryTokens.remove(id)) {
            if (transitioning) combatPositioned.add(id);
        }
    }

    boolean open(Player player, Block block) {
        if (blocks == null || !blocks.open(player, block)) return false;
        lootReservations.remove(new DeathLootPlacement.BlockPosition(block.getX(), block.getY(), block.getZ()));
        saveRequested();
        return true;
    }

    boolean combatDeath(Player player, UUID incident) {return combatOperations.death(player, incident);}

    void combatRespawn(org.bukkit.event.player.PlayerRespawnEvent event, UUID incident) {combatOperations.respawn(event, incident);}

    void processRespawns() {combatOperations.processRespawns();}

    void placePendingLoot() {combatOperations.placePendingLoot();}

    boolean allowsTravel(Player player, Location from, Location to) {
        Location expected = authorized.get(player.getUniqueId());
        if (expected != null && expected.getWorld().equals(to.getWorld()) && expected.distanceSquared(to) < 0.01) return true;
        if (GameEntryService.get().isViewing(player.getUniqueId()) && gg.itzkatze.katze.game.GameWorldManager.isLimbo(to.getWorld())) return true;
        if (from.getWorld().equals(to.getWorld()) && worlds.owns(from.getWorld())) return worlds.withinBounds(to.getBlock());
        return false;
    }

    void reset() {
        if (raceListener != null) raceListener.clear();
        worlds.cancel();
        beaconBeam.remove();
        worlds.cleanup();
        mutations.reset();
        mobs.clear();
        match = null;
        course = null;
        arena = null;
        blocks = null;
        preparing = false;
        transitioning = false;
        pendingRecovery.clear();
        combatPositioned.clear();
        recoveryTokens.clear();
        finisherOperations.clear();
        respawnOperations.clear();
        loadedSnapshot = null;
        preparedRoster = null;
        roundLoot = null;
        preparedLoot = null;
        delayedDrops.clear();
        dropTick = 0;
        dropOrder = 0;
    }

    record RoundLoot(LuckyDrops drops, String packFingerprint, String archive, LegacyItemEffects.Definitions effects,
                     String previousFingerprint, LegacyBlockRecipes.Book blockRecipes,
                     Map<UUID, Consumer<LuckyDropContext>> wishes, RandomLuckyBlocks mixed) {
        List<LuckyDrop> displayedDrops() {
            return mixed == null ? drops.entries() : mixed.variants().stream().flatMap(variant -> variant.drops().entries().stream()).toList();
        }
    }

    private record DelayedDrop(long dueTick, long order, Runnable task) {}

    record PendingLoot(UUID lootId, Location location) {}

    record RespawnOperation(UUID incidentId, Integer spawnIndex) {}

    record FinisherOperation(String encodedItem, boolean delivered) {}

}

