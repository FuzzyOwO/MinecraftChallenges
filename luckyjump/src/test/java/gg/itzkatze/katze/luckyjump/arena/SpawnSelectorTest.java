package gg.itzkatze.katze.luckyjump.arena;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpawnSelectorTest {

    private final SpawnSelector selector = new SpawnSelector();
    private final List<SpawnSelector.Point> line = List.of(new SpawnSelector.Point(0, 0, 0), new SpawnSelector.Point(10, 0, 0), new SpawnSelector.Point(20, 0, 0));

    @Test
    void maximizesDistanceToNearestLivingPlayer() {
        assertEquals(2, selector.choose(line, List.of(new SpawnSelector.Point(1, 0, 0)), Set.of()).orElseThrow());
        assertEquals(1, selector.choose(line, List.of(new SpawnSelector.Point(1, 0, 0), new SpawnSelector.Point(19, 0, 0)), Set.of()).orElseThrow());
    }

    @Test
    void tiesAndEmptyPlayersUseFirstSafeSpawn() {
        assertEquals(0, selector.choose(line, List.of(new SpawnSelector.Point(10, 0, 0)), Set.of()).orElseThrow());
        assertEquals(1, selector.choose(line, List.of(), Set.of(0)).orElseThrow());
        assertTrue(selector.choose(line, List.of(), Set.of(0, 1, 2)).isEmpty());
    }

    @Test
    void considersVerticalDistanceAndReservations() {
        List<SpawnSelector.Point> vertical = List.of(new SpawnSelector.Point(0, 0, 0), new SpawnSelector.Point(0, 20, 0), new SpawnSelector.Point(10, 0, 0));
        assertEquals(1, selector.choose(vertical, List.of(new SpawnSelector.Point(0, 0, 0)), Set.of()).orElseThrow());
        assertEquals(2, selector.choose(vertical, List.of(new SpawnSelector.Point(0, 0, 0)), Set.of(1)).orElseThrow());
    }

}
