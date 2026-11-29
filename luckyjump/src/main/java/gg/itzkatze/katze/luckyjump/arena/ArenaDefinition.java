package gg.itzkatze.katze.luckyjump.arena;

import gg.itzkatze.katze.luckyjump.course.ModuleDefinition.Point;
import gg.itzkatze.katze.schematic.SpongeSchematic;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record ArenaDefinition(String id, SpongeSchematic schematic, Point origin, Point fallback, List<SpawnPoint> spawns, Point beacon) {

    public ArenaDefinition(String id, SpongeSchematic schematic, Point origin, Point fallback, List<SpawnPoint> spawns) {
        this(id, schematic, origin, fallback, spawns, fallback);
    }

    public ArenaDefinition {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Arena ID is required");
        Objects.requireNonNull(schematic);
        Objects.requireNonNull(origin);
        Objects.requireNonNull(fallback);
        Objects.requireNonNull(beacon);
        spawns = List.copyOf(spawns);
        if (spawns.isEmpty()) throw new IllegalArgumentException("Arena requires spawnpoints");
        Set<Point> used = new HashSet<>();
        for (SpawnPoint spawn : spawns) {
            if (!used.add(spawn.point()) || !safe(schematic, spawn.point())) throw new IllegalArgumentException("Unsafe or duplicate arena spawn: " + spawn.point());
        }
        if (!safe(schematic, fallback)) throw new IllegalArgumentException("Unsafe arena loot fallback");
        if (!safe(schematic, beacon)) throw new IllegalArgumentException("Invalid arena beacon position");
    }

    private static boolean safe(SpongeSchematic schematic, Point point) {
        if (point.x() < 0 || point.x() >= schematic.width() || point.z() < 0 || point.z() >= schematic.length()
                || point.y() < 1 || point.y() + 1 >= schematic.height()) return false;
        return !air(schematic.block(point.x(), point.y() - 1, point.z()))
                && air(schematic.block(point.x(), point.y(), point.z()))
                && air(schematic.block(point.x(), point.y() + 1, point.z()));
    }

    private static boolean air(String state) {return state.equals("minecraft:air") || state.equals("minecraft:cave_air") || state.equals("minecraft:void_air");}

    public void requireCapacity(int participants) {
        if (participants < 1 || participants > spawns.size())
            throw new IllegalArgumentException("Arena capacity " + spawns.size() + " is insufficient for " + participants + " participants");
    }

    public record SpawnPoint(Point point, float yaw, float pitch) {

        public SpawnPoint {Objects.requireNonNull(point);}

    }

}
