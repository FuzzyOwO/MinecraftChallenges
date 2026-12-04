package gg.itzkatze.katze.luckyjump;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class LuckyJumpPlateTracker {

    private final Map<UUID, Plate> occupied = new HashMap<>();

    boolean enter(UUID player, String world, int x, int y, int z) {
        Plate plate = new Plate(world, x, y, z);
        return !plate.equals(occupied.put(player, plate));
    }

    void leave(UUID player) {occupied.remove(player);}

    void clear() {occupied.clear();}

    private record Plate(String world, int x, int y, int z) {}

}
