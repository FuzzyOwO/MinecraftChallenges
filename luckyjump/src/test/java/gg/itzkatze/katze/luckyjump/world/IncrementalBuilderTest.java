package gg.itzkatze.katze.luckyjump.world;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class IncrementalBuilderTest {

    @Test
    void limitsWorkEachTickAndWaitsForAllJobs() {
        AtomicInteger blocks = new AtomicInteger(), ready = new AtomicInteger();
        IncrementalBuilder builder = new IncrementalBuilder(4, ready::incrementAndGet, e -> fail(e));
        builder.add(() -> blocks.incrementAndGet() == 5);
        builder.add(() -> blocks.incrementAndGet() == 9);
        builder.tick();
        assertEquals(4, blocks.get());
        assertEquals(0, ready.get());
        builder.tick();
        assertEquals(8, blocks.get());
        assertEquals(0, ready.get());
        builder.tick();
        assertEquals(9, blocks.get());
        assertEquals(1, ready.get());
        builder.tick();
        assertEquals(1, ready.get());
    }

    @Test
    void cancelAndFailureNeverReportReadiness() {
        AtomicInteger ready = new AtomicInteger(), failed = new AtomicInteger();
        IncrementalBuilder canceled = new IncrementalBuilder(4, ready::incrementAndGet, e -> failed.incrementAndGet());
        canceled.add(() -> false);
        canceled.cancel();
        canceled.tick();
        assertEquals(0, ready.get());
        IncrementalBuilder broken = new IncrementalBuilder(4, ready::incrementAndGet, e -> failed.incrementAndGet());
        broken.add(() -> {throw new IllegalStateException("broken");});
        broken.tick();
        broken.tick();
        assertEquals(1, failed.get());
        assertEquals(0, ready.get());
    }

}
