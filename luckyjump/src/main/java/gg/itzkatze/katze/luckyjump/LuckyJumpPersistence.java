package gg.itzkatze.katze.luckyjump;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.itzkatze.katze.util.JsonFiles;
import gg.itzkatze.katze.util.WorldStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;

public final class LuckyJumpPersistence {

    private final Path path;
    private final String minecraftVersion;
    public LuckyJumpPersistence(String minecraftVersion) {
        this(WorldStorage.getFilePath("luckyjump.json"), minecraftVersion);
    }

    public LuckyJumpPersistence(Path path, String minecraftVersion) {
        this.path = Objects.requireNonNull(path);
        this.minecraftVersion = Objects.requireNonNull(minecraftVersion);
    }

    private static void validateStructure(LuckyJumpSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.schemaVersion() != LuckyJumpSnapshot.SCHEMA_VERSION) throw new IllegalArgumentException("Unsupported LuckyJump snapshot version");
        snapshot.restoreMatch();
    }

    private static void require(JsonObject json, String... names) {
        if (json == null) throw new IllegalArgumentException("Missing object");
        for (String name : names) if (!json.has(name) || json.get(name).isJsonNull()) throw new IllegalArgumentException("Missing field: " + name);
    }

    public void save(LuckyJumpSnapshot snapshot) throws IOException {
        validateStructure(snapshot);
        if (!minecraftVersion.equals(snapshot.minecraftVersion())) throw new IllegalArgumentException("Incompatible Minecraft version");
        JsonFiles.write(path, snapshot);
    }

    public LuckyJumpSnapshot load() throws IOException {
        if (!Files.exists(path)) return null;
        try {
            JsonObject json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            require(json, "schemaVersion", "minecraftVersion", "match", "assetFingerprints", "extensions");
            JsonObject match = json.getAsJsonObject("match");
            require(
                    match,
                    "roundId",
                    "checkpointCount",
                    "participants",
                    "phase",
                    "phaseGeneration",
                    "raceTicks",
                    "activeTicks",
                    "firstFinishTick",
                    "pendingFinisherRewards",
                    "resultsEmitted"
            );
            JsonArray participants = match.getAsJsonArray("participants");
            for (JsonElement entry : participants) {
                require(
                        entry.getAsJsonObject(), "playerId", "name", "sideId", "checkpoints", "lives", "jumpFails", "arenaDeaths", "kills",
                        "finished", "rewarded", "forfeited", "raceIncidents", "arenaIncidents", "departures"
                );
            }
            LuckyJumpSnapshot snapshot = JsonFiles.read(path, LuckyJumpSnapshot.class);
            validateStructure(snapshot);
            if (!minecraftVersion.equals(snapshot.minecraftVersion())) throw new IllegalArgumentException("Incompatible Minecraft version");
            return snapshot;
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid LuckyJump recovery data; the save was not changed", exception);
        }
    }

    public void validate(LuckyJumpSnapshot snapshot, Map<String, String> availableFingerprints) {
        validateStructure(snapshot);
        if (!minecraftVersion.equals(snapshot.minecraftVersion())) throw new IllegalArgumentException("Incompatible Minecraft version");
        for (Map.Entry<String, String> asset : snapshot.assetFingerprints().entrySet()) {
            if (!asset.getValue().equals(availableFingerprints.get(asset.getKey())))
                throw new IllegalArgumentException("Missing or changed LuckyJump asset: " + asset.getKey());
        }
    }

}
