package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpPlateTrackerTest {

    @Test
    void onlyReportsAnEntryUntilThePlayerLeavesThePlate() {
        LuckyJumpPlateTracker tracker = new LuckyJumpPlateTracker();
        UUID player = UUID.randomUUID();
        assertTrue(tracker.enter(player, "world", 1, 2, 3));
        assertFalse(tracker.enter(player, "world", 1, 2, 3));
        tracker.leave(player);
        assertTrue(tracker.enter(player, "world", 1, 2, 3));
        assertTrue(tracker.enter(player, "world", 2, 2, 3));
    }

}
