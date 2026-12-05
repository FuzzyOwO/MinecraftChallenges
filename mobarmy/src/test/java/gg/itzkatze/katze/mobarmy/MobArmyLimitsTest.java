package gg.itzkatze.katze.mobarmy;

import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MobArmyLimitsTest {

    private static final MobLimitTable LIMITS = MobLimitTable.parse(List.of("ZOMBIE: 500", "CREAKING: 0"));

    @Test void capsComeFromTheTableWhileLimitsAreOn() {
        assertEquals(500, MobArmyGame.limit(LIMITS, true, EntityType.ZOMBIE));
        assertEquals(MobLimitTable.UNLIMITED, MobArmyGame.limit(LIMITS, true, EntityType.COW));
    }

    @Test void turningLimitsOffUncapsMobsButKeepsDisabledMobsDisabled() {
        assertEquals(MobLimitTable.UNLIMITED, MobArmyGame.limit(LIMITS, false, EntityType.ZOMBIE));
        assertEquals(0, MobArmyGame.limit(LIMITS, false, EntityType.CREAKING));
    }

    @Test void reloadReadsAnInstalledFileIntoTheTable(@TempDir Path directory) throws IOException {
        Path file = Files.writeString(directory.resolve("mobarmy-limits.yml"), "ZOMBIE: 5\nCOW: 0\n");

        MobLimitTable loaded = MobArmyGame.reload(MobLimitTable.EMPTY, file);

        assertEquals(5, loaded.cap(EntityType.ZOMBIE));
        assertEquals(0, loaded.cap(EntityType.COW));
        assertEquals(MobLimitTable.UNLIMITED,
                MobArmyGame.reload(loaded, directory.resolve("missing.yml")).cap(EntityType.ZOMBIE));
    }
}
