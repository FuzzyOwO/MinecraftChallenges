package gg.itzkatze.katze.luckyjump.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaCatalogTest {

    @Test
    void developmentArenaHasSixteenDistinctSafeSpawns() throws Exception {
        ArenaDefinition arena = ArenaCatalog.development();
        assertEquals(16, arena.spawns().size());
        assertEquals(arena.spawns().size(), arena.spawns().stream().map(ArenaDefinition.SpawnPoint::point).distinct().count());
        assertTrue(arena.schematic().width() > 0);
        assertThrows(IllegalArgumentException.class, () -> arena.requireCapacity(17));
        assertDoesNotThrow(() -> arena.requireCapacity(16));
    }

}
