package gg.itzkatze.katze.luckyjump.loot;

import gg.itzkatze.katze.luckyjump.arena.ArenaDefinition;
import gg.itzkatze.katze.luckyjump.course.ModuleDefinition.Point;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class DeathLootPlacement {

    private DeathLootPlacement() {}

    public static Optional<BlockPosition> find(Location death, ArenaDefinition arena, Set<BlockPosition> reserved) {
        Objects.requireNonNull(death);
        Objects.requireNonNull(arena);
        Objects.requireNonNull(reserved);
        World world = Objects.requireNonNull(death.getWorld(), "Death location has no world");
        Point origin = arena.origin();
        int width = arena.schematic().width(), height = arena.schematic().height(), length = arena.schematic().length();
        boolean inside = Double.isFinite(death.getX()) && Double.isFinite(death.getY()) && Double.isFinite(death.getZ())
                && death.getX() >= origin.x() && death.getX() < (long) origin.x() + width
                && death.getY() >= origin.y() && death.getY() < (long) origin.y() + height
                && death.getZ() >= origin.z() && death.getZ() < (long) origin.z() + length;
        double centerX = inside ? death.getX() : origin.x() + arena.fallback().x() + 0.5;
        double centerY = inside ? death.getY() : origin.y() + arena.fallback().y();
        double centerZ = inside ? death.getZ() : origin.z() + arena.fallback().z() + 0.5;
        BlockPosition best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int x = 0; x < width; x++)
            for (int y = 1; y + 1 < height; y++)
                for (int z = 0; z < length; z++) {
                    BlockPosition candidate = new BlockPosition(origin.x() + x, origin.y() + y, origin.z() + z);
                    if (reserved.contains(candidate)) continue;
                    double dx = candidate.x() + 0.5 - centerX, dy = candidate.y() - centerY, dz = candidate.z() + 0.5 - centerZ;
                    double distance = dx * dx + dy * dy + dz * dz;
                    if (distance > bestDistance || (distance == bestDistance && best != null && compare(candidate, best) >= 0)) continue;
                    if (!safe(world, candidate)) continue;
                    best = candidate;
                    bestDistance = distance;
                }
        return Optional.ofNullable(best);
    }

    private static int compare(BlockPosition a, BlockPosition b) {
        int x = Integer.compare(a.x(), b.x());
        if (x != 0) return x;
        int y = Integer.compare(a.y(), b.y());
        return y != 0 ? y : Integer.compare(a.z(), b.z());
    }

    private static boolean safe(World world, BlockPosition pos) {
        Block floor = world.getBlockAt(pos.x(), pos.y() - 1, pos.z());
        Block cell = world.getBlockAt(pos.x(), pos.y(), pos.z());
        Block head = world.getBlockAt(pos.x(), pos.y() + 1, pos.z());
        Material floorType = floor.getType();
        return cell.isEmpty() && head.isEmpty() && !floor.isPassable() && !floor.isLiquid()
                && floorType != Material.MAGMA_BLOCK && floorType != Material.CACTUS && floorType != Material.CAMPFIRE
                && floorType != Material.SOUL_CAMPFIRE && floorType != Material.FIRE && floorType != Material.SOUL_FIRE;
    }

    public record BlockPosition(int x, int y, int z) {}

}
