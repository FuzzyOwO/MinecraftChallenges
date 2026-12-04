package gg.itzkatze.katze.luckyjump;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.luckyjump.arena.ArenaCatalog;
import gg.itzkatze.katze.luckyjump.course.CourseAssets;
import gg.itzkatze.katze.luckyjump.course.CourseDefinition;
import gg.itzkatze.katze.luckyjump.course.CoursePlan;
import gg.itzkatze.katze.luckyjump.course.CoursePlanner;
import gg.itzkatze.katze.luckyjump.course.ExampleAssets;
import gg.itzkatze.katze.luckyjump.course.ModuleDefinition;
import gg.itzkatze.katze.luckyjump.loot.DeathLootStore;
import gg.itzkatze.katze.luckyjump.loot.LuckyBlockService;
import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

final class LuckyJumpRecovery {

    private static final Gson GSON = new Gson();
    private final LuckyJumpGame game;
    private LuckyJumpSnapshot loaded;

    LuckyJumpRecovery(LuckyJumpGame game) {this.game = game;}

    static void validateRuntime(RuntimeState state, LuckyJumpMatch match, int spawnCount) {
        if (state == null || state.counts() == null || state.placements() == null || state.initialSpawns() == null
                || state.protection() == null || state.pendingRespawns() == null || state.pendingLoot() == null
                || state.pendingRaceRecoveries() == null || state.raceFailures() == null || state.combatPositioned() == null
                || state.respawnOperations() == null || state.finisherOperations() == null) throw new IllegalArgumentException("Incomplete LuckyJump runtime");
        Set<UUID> roster = match.participants().stream().map(LuckyJumpParticipant::playerId).collect(java.util.stream.Collectors.toSet());
        if (!roster.containsAll(state.protection().keySet()) || !roster.containsAll(state.pendingRespawns())
                || !roster.containsAll(state.pendingRaceRecoveries().keySet()) || !roster.containsAll(state.raceFailures().keySet())
                || !roster.containsAll(state.combatPositioned()) || !state.respawnOperations().keySet().equals(state.pendingRespawns())
                || state.protection().values().stream().anyMatch(value -> value == null || value < 1 || value > 60)) {
            throw new IllegalArgumentException("Invalid runtime participant state");
        }
        if ((!state.pendingRespawns().isEmpty() || state.transitioning() || !state.combatPositioned().isEmpty())
                && match.phase() != LuckyJumpMatch.Phase.COMBAT && match.phase() != LuckyJumpMatch.Phase.RESULTS) throw new IllegalArgumentException(
                "Combat operation outside combat");
        if (match.phase() == LuckyJumpMatch.Phase.PREPARING && (!state.pendingLoot().isEmpty() || !state.protection().isEmpty()
                || !state.pendingRaceRecoveries().isEmpty() || !state.raceFailures().isEmpty() || !state.finisherOperations().isEmpty())) {
            throw new IllegalArgumentException("Preparing round has gameplay state");
        }
        Map<UUID, LuckyJumpParticipant.State> savedPlayers = new HashMap<>();
        match.snapshot().participants().forEach(player -> savedPlayers.put(player.playerId(), player));
        for (Map.Entry<UUID, UUID> entry : state.raceFailures().entrySet()) {
            if (entry.getValue() == null || !savedPlayers.get(entry.getKey()).raceIncidents().contains(entry.getValue())) throw new IllegalArgumentException(
                    "Unknown race incident");
        }
        for (Map.Entry<UUID, UUID> entry : state.pendingRaceRecoveries().entrySet()) {
            if (entry.getValue() == null || !entry.getValue().equals(state.raceFailures().get(entry.getKey())))
                throw new IllegalArgumentException("Invalid race recovery");
        }
        if (!state.finisherOperations().keySet().equals(match.pendingFinisherRewards())) throw new IllegalArgumentException("Invalid finisher ownership");
        for (LuckyJumpGame.FinisherOperation operation : state.finisherOperations().values()) {
            if (operation == null || operation.encodedItem() == null || operation.encodedItem().isBlank()) throw new IllegalArgumentException("Invalid finisher reward");
            try {Base64.getDecoder().decode(operation.encodedItem());} catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        "Invalid finisher encoding",
                        exception
                );
            }
        }
        for (Map.Entry<UUID, LuckyJumpGame.RespawnOperation> entry : state.respawnOperations().entrySet()) {
            LuckyJumpGame.RespawnOperation operation = entry.getValue();
            if (operation == null || operation.incidentId() == null || (operation.spawnIndex() != null && (operation.spawnIndex() < 0 || operation.spawnIndex() >= spawnCount))
                    || !match.participant(entry.getKey()).alive() || !savedPlayers.get(entry.getKey()).arenaIncidents().contains(operation.incidentId()))
                throw new IllegalArgumentException("Invalid respawn operation");
        }
    }

    private static void validatePendingLoot(RuntimeState state, JsonObject lootJson) {
        LuckyJumpLootSnapshot.State loot = GSON.fromJson(lootJson, LuckyJumpLootSnapshot.State.class);
        if (loot == null || loot.incidents() == null || loot.loot() == null || loot.deathBlocks() == null) throw new IllegalArgumentException(
                "Incomplete death loot state");
        Map<UUID, UUID> incidents = new HashMap<>();
        for (LuckyJumpLootSnapshot.Incident incident : loot.incidents()) {
            if (incident == null || incident.incidentId() == null || incident.lootId() == null || incidents.putIfAbsent(incident.incidentId(), incident.lootId()) != null)
                throw new IllegalArgumentException("Invalid death loot incident");
        }
        Set<UUID> stored = new HashSet<>();
        for (LuckyJumpLootSnapshot.Loot item : loot.loot()) {
            if (item == null || item.lootId() == null || !stored.add(item.lootId())) throw new IllegalArgumentException("Invalid stored death loot");
        }
        Set<UUID> placed = new HashSet<>();
        for (LuckyJumpLootSnapshot.DeathBlock block : loot.deathBlocks()) {
            if (block == null || block.lootId() == null || !placed.add(block.lootId())) throw new IllegalArgumentException("Invalid placed death loot");
        }
        Set<UUID> seenIncidents = new HashSet<>(), seenLoot = new HashSet<>();
        for (Pending pending : state.pendingLoot()) {
            if (pending == null || pending.incident() == null || pending.lootId() == null || !Double.isFinite(pending.x()) || !Double.isFinite(pending.y()) || !Double.isFinite(
                    pending.z())
                    || !seenIncidents.add(pending.incident()) || !seenLoot.add(pending.lootId()) || !pending.lootId().equals(incidents.get(pending.incident()))
                    || !stored.contains(pending.lootId()) || placed.contains(pending.lootId())) throw new IllegalArgumentException("Invalid pending death loot");
        }
    }

    private static CourseDefinition counts(CoursePlan plan) {
        int easy = 0, medium = 0, hard = 0;
        for (CoursePlan.Placement placement : plan.placements()) {
            switch (placement.module().category()) {
                case EASY -> easy++;
                case MEDIUM -> medium++;
                case HARD -> hard++;
                default -> {}
            }
        }
        return new CourseDefinition(easy, medium, hard);
    }

    void load() {
        try {loaded = new LuckyJumpPersistence(Bukkit.getMinecraftVersion()).load();} catch (IOException | RuntimeException exception) {
            throw new IllegalStateException(
                    "Unable to load LuckyJump recovery data",
                    exception
            );
        }
    }

    void save() {
        if (game.match == null) return;
        boolean preparing = game.match.phase() == LuckyJumpMatch.Phase.PREPARING;
        if (!preparing && !game.worlds.ready()) throw new IllegalStateException("Cannot checkpoint an active LuckyJump without its worlds");
        CourseDefinition counts = counts(game.course);
        List<Pending> pending = game.pendingLoot.entrySet().stream().map(entry -> new Pending(
                entry.getKey(), entry.getValue().lootId(),
                entry.getValue().location().getX(), entry.getValue().location().getY(), entry.getValue().location().getZ()
        )).toList();
        RuntimeState state = new RuntimeState(
                counts,
                CoursePlanner.save(game.course),
                Map.copyOf(game.initialSpawns),
                Map.copyOf(game.protection),
                Set.copyOf(game.pendingRespawn),
                pending,
                Map.copyOf(game.pendingRecovery),
                game.raceListener.snapshotFailures(),
                game.transitioning,
                Set.copyOf(game.combatPositioned),
                Map.copyOf(game.respawnOperations),
                Map.copyOf(game.finisherOperations)
        );
        JsonObject extension = new JsonObject();
        extension.add("runtime", GSON.toJsonTree(state));
        if (game.roundLoot.packFingerprint() != null) {
            extension.addProperty("overpoweredLoot", game.roundLoot.packFingerprint());
            extension.addProperty("overpoweredLootVersion", 2);
        }
        if (!game.roundLoot.archive().isEmpty()) extension.addProperty("overpoweredArchive", game.roundLoot.archive());
        if (game.roundLoot.mixed() != null) {
            extension.add("overpoweredArchives", GSON.toJsonTree(game.roundLoot.mixed().variants().stream().map(variant -> variant.archive()).toList()));
        }
        if (!preparing) {
            extension.add("loot", LuckyJumpLootSnapshot.capture(game.mutations, game.blocks, game.deathLoot));
            extension.add("world", LuckyJumpWorldSnapshot.capture(game.worlds, game.mutations, game.mobs));
        }
        Map<String, String> fingerprints = new HashMap<>();
        for (CoursePlan.Placement placement : game.course.placements()) fingerprints.put(placement.module().id(), placement.module().fingerprint());
        fingerprints.put("arena:" + game.arena.id(), game.arena.schematic().fingerprint());
        try {
            new LuckyJumpPersistence(Bukkit.getMinecraftVersion()).save(LuckyJumpSnapshot.capture(
                    Bukkit.getMinecraftVersion(),
                    game.match,
                    fingerprints,
                    extension
            ));
        } catch (IOException exception) {throw new IllegalStateException("Unable to save LuckyJump", exception);}
    }

    void restore() {
        if (loaded == null) throw new IllegalStateException("Saved LuckyJump round is missing");
        try {
            JsonObject extension = loaded.extensions();
            if (!extension.has("runtime")) throw new IllegalArgumentException("Incomplete LuckyJump recovery state");
            String savedPack = extension.has("overpoweredLoot") ? extension.get("overpoweredLoot").getAsString() : null;
            String savedArchive = extension.has("overpoweredArchive") ? extension.get("overpoweredArchive").getAsString() : "";
            List<String> savedArchives = null;
            if (LuckyJumpSettings.PackChoice.RANDOM.equals(savedArchive)) {
                if (savedPack == null || !extension.has("overpoweredArchives")) throw new IOException("Missing saved random LuckyJump packs");
                savedArchives = List.of(GSON.fromJson(extension.get("overpoweredArchives"), String[].class));
            }
            var loot = game.loadRoundLoot(savedPack == null ? LuckyJumpSettings.LootMode.NORMAL : LuckyJumpSettings.LootMode.OVERPOWERED,
                    savedArchive, savedArchives);
            int lootVersion = extension.has("overpoweredLootVersion") ? extension.get("overpoweredLootVersion").getAsInt() : 1;
            String loadedFingerprint = switch (lootVersion) {
                case 1 -> loot.previousFingerprint();
                case 2 -> loot.packFingerprint();
                default -> throw new IOException("Unsupported saved LuckyJump loot version: " + lootVersion);
            };
            if (!Objects.equals(savedPack, loadedFingerprint)) throw new IOException("LuckyJump overpowered loot changed during the saved round");
            boolean savedPreparing = loaded.match().phase() == LuckyJumpMatch.Phase.PREPARING;
            if (!savedPreparing && (!extension.has("loot") || !extension.has("world"))) throw new IllegalArgumentException("Incomplete LuckyJump world state");
            JsonObject runtime = extension.getAsJsonObject("runtime");
            for (String field : List.of(
                    "counts", "placements", "initialSpawns", "protection", "pendingRespawns", "pendingLoot",
                    "pendingRaceRecoveries", "raceFailures", "transitioning", "combatPositioned", "respawnOperations", "finisherOperations"
            )) {
                if (!runtime.has(field) || runtime.get(field).isJsonNull()) throw new IllegalArgumentException("Missing runtime field: " + field);
            }
            RuntimeState state = GSON.fromJson(runtime, RuntimeState.class);
            if (state == null || state.counts() == null || state.placements() == null || state.initialSpawns() == null
                    || state.protection() == null || state.pendingRespawns() == null || state.pendingLoot() == null || state.pendingRaceRecoveries() == null
                    || state.raceFailures() == null || state.combatPositioned() == null || state.respawnOperations() == null || state.finisherOperations() == null)
                throw new IllegalArgumentException("Incomplete LuckyJump runtime");
            CourseAssets assets = CourseAssets.load(ExampleAssets.moduleRoot(KatzeGames.get().getDataDirectory().toPath()));
            CoursePlan course = CoursePlanner.restore(state.counts(), assets.pools(), state.placements());
            game.arena = ArenaCatalog.development();
            Map<String, String> fingerprints = new HashMap<>();
            for (List<ModuleDefinition> pool : assets.pools().values()) for (ModuleDefinition module : pool) fingerprints.put(module.id(), module.fingerprint());
            fingerprints.put("arena:" + game.arena.id(), game.arena.schematic().fingerprint());
            new LuckyJumpPersistence(Bukkit.getMinecraftVersion()).validate(loaded, fingerprints);
            LuckyJumpMatch restored = loaded.restoreMatch();
            List<UUID> roster = restored.participants().stream().map(LuckyJumpParticipant::playerId).toList();
            validateRuntime(state, restored, game.arena.spawns().size());
            for (LuckyJumpGame.FinisherOperation operation : state.finisherOperations().values())
                org.bukkit.inventory.ItemStack.deserializeBytes(Base64
                        .getDecoder()
                        .decode(operation.encodedItem()));
            if (!savedPreparing) validatePendingLoot(state, extension.getAsJsonObject("loot"));
            if (!state.initialSpawns().keySet().equals(Set.copyOf(roster)) || new HashSet<>(state.initialSpawns().values()).size() != roster.size()
                    || state.initialSpawns().values().stream().anyMatch(i -> i == null || i < 0 || i >= game.arena.spawns().size())) throw new IllegalArgumentException(
                    "Invalid saved arena assignments");
            game.course = course;
            game.match = restored;
            game.roundLoot = loot;
            game.preparing = savedPreparing;
            game.initialSpawns.clear();
            game.initialSpawns.putAll(state.initialSpawns());
            game.protection.clear();
            game.protection.putAll(state.protection());
            game.pendingRespawn.clear();
            game.pendingRespawn.addAll(state.pendingRespawns());
            game.respawnOperations.clear();
            game.respawnOperations.putAll(state.respawnOperations());
            game.finisherOperations.clear();
            game.finisherOperations.putAll(state.finisherOperations());
            game.pendingRecovery.clear();
            game.pendingRecovery.putAll(state.pendingRaceRecoveries());
            game.raceListener.restoreFailures(state.raceFailures());
            game.transitioning = state.transitioning();
            game.combatPositioned.clear();
            game.combatPositioned.addAll(state.combatPositioned());
            game.deathLoot = new DeathLootStore();
            game.mutations.reset();
            game.blocks = new LuckyBlockService(
                    restored.roundId(), loot.drops(), game.deathLoot, game.mutations, game.random,
                    (id, failure) -> KatzeGames.get().getLogger().warning("LuckyJump drop " + id + ": " + failure),
                    (ticks, task) -> game.scheduleDrop(restored.roundId(), ticks, task), loot.mixed(),
                    game.worlds::coursePosition
            );
            if (savedPreparing) {
                UUID round = restored.roundId();
                game.worlds.resumePreparation(
                        round, course, roster, game.arena, () -> {
                            if (game.match != restored || !round.equals(game.match.roundId())) return;
                            for (UUID id : roster)
                                for (ModuleDefinition.Point point : course.luckyBlocks()) {
                                    ModuleDefinition.Point actual = game.worlds.lanePoint(id, point);
                                    game.blocks.registerOriginal(game.worlds.lane(id).getBlockAt(actual.x(), actual.y(), actual.z()));
                                }
                            game.match.ready();
                            game.preparing = false;
                            LuckyJumpGame.saveRequested();
                        }, failure -> {
                            game.preparing = true;
                            KatzeGames.get().getLogger().severe("LuckyJump saved preparation failed: " + failure.getMessage());
                            KatzeGames.broadcast(net.kyori.adventure.text.Component.translatable("katze.luckyjump.error.assets"));
                        }
                );
            } else {
                game.worlds.restore(restored.roundId(), course, roster, game.arena, game.race());
                LuckyJumpLootSnapshot.restore(extension.getAsJsonObject("loot"), game.mutations, game.blocks, game.deathLoot);
                LuckyJumpWorldSnapshot.restore(extension.getAsJsonObject("world"), game.worlds, game.mutations, game.mobs);
                game.blocks.refreshVisuals();
            }
            game.pendingLoot.clear();
            for (Pending pending : state.pendingLoot()) {
                if (pending == null || pending.incident() == null || pending.lootId() == null || !Double.isFinite(pending.x()) || !Double.isFinite(pending.y()) || !Double.isFinite(
                        pending.z())) throw new IllegalArgumentException("Invalid pending loot");
                game.pendingLoot.put(
                        pending.incident(),
                        new LuckyJumpGame.PendingLoot(pending.lootId(), new Location(game.worlds.arenaWorld(), pending.x(), pending.y(), pending.z()))
                );
            }
            game.lootReservations.clear();
            game.blocks.deathBlocks().keySet().forEach(p -> game.lootReservations.add(new gg.itzkatze.katze.luckyjump.loot.DeathLootPlacement.BlockPosition(
                    p.x(),
                    p.y(),
                    p.z()
            )));
            game.recoveryTokens.clear();
            if (game.combat()) for (LuckyJumpParticipant participant : restored.participants()) if (participant.alive()) game.recoveryTokens.add(participant.playerId());
        } catch (IOException | RuntimeException exception) {throw new IllegalStateException("Unable to restore LuckyJump; recovery data was preserved", exception);}
    }

    record Pending(UUID incident, UUID lootId, double x, double y, double z) {}

    record RuntimeState(CourseDefinition counts, List<CoursePlanner.SavedPlacement> placements,
                        Map<UUID, Integer> initialSpawns, Map<UUID, Integer> protection,
                        Set<UUID> pendingRespawns, List<Pending> pendingLoot, Map<UUID, UUID> pendingRaceRecoveries,
                        Map<UUID, UUID> raceFailures, boolean transitioning, Set<UUID> combatPositioned,
                        Map<UUID, LuckyJumpGame.RespawnOperation> respawnOperations,
                        Map<UUID, LuckyJumpGame.FinisherOperation> finisherOperations) {}

}

