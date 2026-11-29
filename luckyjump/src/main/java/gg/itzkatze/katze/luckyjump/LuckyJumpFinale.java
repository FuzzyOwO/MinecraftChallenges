package gg.itzkatze.katze.luckyjump;

import org.bukkit.Material;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class LuckyJumpFinale {
    private LuckyJumpFinale() {}

    static boolean shouldAnnounce(int seconds) {return seconds == 60 || seconds == 30 || seconds == 15 || (seconds >= 1 && seconds <= 10);}

    static Material glass(int seconds, long elapsedTicks) {
        if (seconds <= 10) return (elapsedTicks / 10) % 2 == 0 ? Material.RED_STAINED_GLASS : Material.WHITE_STAINED_GLASS;
        if (seconds <= 15) return Material.ORANGE_STAINED_GLASS;
        if (seconds <= 30) return Material.YELLOW_STAINED_GLASS;
        return Material.GREEN_STAINED_GLASS;
    }

    static UUID nearest(List<Candidate> candidates) {
        return candidates.stream().min(Comparator.comparingDouble(Candidate::distanceSquared).thenComparing(Candidate::playerId)).map(Candidate::playerId).orElse(null);
    }

    record Candidate(UUID playerId, double distanceSquared) {}
}
