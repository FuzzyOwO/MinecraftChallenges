package gg.itzkatze.katze.luckyjump.world;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

final class IncrementalBuilder {

    private final int budget;
    private final Runnable ready;
    private final Consumer<RuntimeException> failed;
    private final Deque<BooleanSupplier> work = new ArrayDeque<>();
    private boolean stopped;

    IncrementalBuilder(int budget, Runnable ready, Consumer<RuntimeException> failed) {
        if (budget < 1) throw new IllegalArgumentException("Build budget must be positive");
        this.budget = budget;
        this.ready = Objects.requireNonNull(ready);
        this.failed = Objects.requireNonNull(failed);
    }

    void add(BooleanSupplier step) {
        if (stopped) throw new IllegalStateException("Builder is stopped");
        work.addLast(Objects.requireNonNull(step));
    }

    void tick() {
        if (stopped) return;
        try {
            for (int i = 0; i < budget && !work.isEmpty(); i++) {
                if (work.getFirst().getAsBoolean()) work.removeFirst();
            }
        } catch (RuntimeException exception) {
            cancel();
            failed.accept(exception);
            return;
        }
        if (work.isEmpty()) {
            stopped = true;
            ready.run();
        }
    }

    void cancel() {
        stopped = true;
        work.clear();
    }

}
