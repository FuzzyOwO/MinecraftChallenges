package gg.itzkatze.katze.luckyjump;

import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Objects;

public record LuckyJumpSnapshot(int schemaVersion, String minecraftVersion, LuckyJumpMatch.State match,
                                Map<String, String> assetFingerprints, JsonObject extensions) {

    public static final int SCHEMA_VERSION = 1;

    public LuckyJumpSnapshot {
        if (schemaVersion != SCHEMA_VERSION || minecraftVersion == null || minecraftVersion.isBlank() || match == null
                || assetFingerprints == null || extensions == null) throw new IllegalArgumentException("Incomplete or unsupported LuckyJump snapshot");
        assetFingerprints = Map.copyOf(assetFingerprints);
        for (Map.Entry<String, String> entry : assetFingerprints.entrySet()) {
            if (entry.getKey().isBlank() || entry.getValue().isBlank()) throw new IllegalArgumentException("Invalid asset fingerprint");
        }
        extensions = extensions.deepCopy();
    }

    public static LuckyJumpSnapshot capture(String minecraftVersion, LuckyJumpMatch match, Map<String, String> assetFingerprints, JsonObject extensions) {
        return new LuckyJumpSnapshot(SCHEMA_VERSION, minecraftVersion, Objects.requireNonNull(match).snapshot(), assetFingerprints, extensions);
    }

    @Override
    public JsonObject extensions() {return extensions.deepCopy();}

    public LuckyJumpMatch restoreMatch() {return LuckyJumpMatch.restore(match);}

}
