package gg.itzkatze.katze.luckyjump.arena;

import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

public final class SpawnSelector {

    public OptionalInt choose(List<Point> spawns, List<Point> livingPlayers, Set<Integer> unsafeOrReserved) {
        int best = -1;
        double bestDistance = -1;
        for (int index = 0; index < spawns.size(); index++) {
            if (unsafeOrReserved.contains(index)) continue;
            double nearest = Double.POSITIVE_INFINITY;
            for (Point player : livingPlayers) {
                nearest = Math.min(nearest, spawns.get(index).distanceSquared(player));
            }
            if (best == -1 || nearest > bestDistance) {
                best = index;
                bestDistance = nearest;
            }
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    public record Point(double x, double y, double z) {

        public Point {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                throw new IllegalArgumentException("Coordinates must be finite");
            }
        }

        public double distanceSquared(Point other) {
            double dx = x - other.x;
            double dy = y - other.y;
            double dz = z - other.z;
            return dx * dx + dy * dy + dz * dz;
        }

    }

}
