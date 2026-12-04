package gg.itzkatze.katze.luckyjump;

import com.google.gson.JsonObject;
import gg.itzkatze.katze.luckyjump.loot.LuckyMobListener;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker;
import gg.itzkatze.katze.luckyjump.world.LuckyJumpWorlds;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpWorldSnapshotTest {

    @Test
    void rejectsUnknownSnapshotVersionBeforeRecovery() throws Exception {
        LuckyJumpWorlds worlds = new LuckyJumpWorlds();
        Field ready = LuckyJumpWorlds.class.getDeclaredField("ready");
        ready.setAccessible(true);
        ready.setBoolean(worlds, true);
        BlockMutationTracker tracker = new BlockMutationTracker(block -> true, block -> false);
        LuckyMobListener mobs = new LuckyMobListener();
        JsonObject snapshot = LuckyJumpWorldSnapshot.capture(worlds, tracker, mobs);
        snapshot.addProperty("version", 999);
        assertThrows(IllegalArgumentException.class, () -> LuckyJumpWorldSnapshot.restore(snapshot, worlds, tracker, mobs));
        assertTrue(mobs.policies().isEmpty());
        assertTrue(tracker.snapshot().isEmpty());
    }

}
