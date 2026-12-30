package net.fly.adrenaline.util;

import java.util.concurrent.atomic.AtomicLongArray;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.fly.adrenaline.natives.NativeRuntimeStats.StageTimer;

public final class WorldgenOtherStats {
    private static volatile Samples samples = new Samples();

    private WorldgenOtherStats() {}

    public static void reset() {
        if (BuildConfig.DEBUG) samples = new Samples();
    }

    public static Work begin(Phase phase) {
        return BuildConfig.DEBUG ? new Work(samples, phase) : null;
    }

    public static Snapshot snapshot() {
        Samples current = samples;
        return new Snapshot(current.averages.get(Phase.REFERENCE.ordinal()),
            current.averages.get(Phase.BLENDING_PREPARATION.ordinal()) + current.averages.get(Phase.BLENDING.ordinal()));
    }

    public enum Phase {
        REFERENCE,
        BLENDING_PREPARATION,
        BLENDING
    }

    public record Snapshot(long referenceNanos, long blendingNanos) {
        public long totalNanos() {
            return this.referenceNanos + this.blendingNanos;
        }
    }

    private static final class Samples {
        private final AtomicLongArray averages = new AtomicLongArray(Phase.values().length);

        private void record(Phase phase, long nanos) {
            int index = phase.ordinal();
            long current;
            long updated;
            do {
                current = this.averages.get(index);
                updated = current == 0L ? nanos : current + (nanos - current) / 100L;
            } while (!this.averages.compareAndSet(index, current, updated));
        }
    }

    public static final class Work implements AutoCloseable {
        private final Samples samples;
        private final Phase phase;
        private final StageTimer previous;
        private final long startedNanos;

        private Work(Samples samples, Phase phase) {
            this.samples = samples;
            this.phase = phase;
            this.previous = NativeRuntimeStats.suspendStage();
            this.startedNanos = System.nanoTime();
        }

        @Override
        public void close() {
            long elapsed = System.nanoTime() - this.startedNanos;
            NativeRuntimeStats.resumeStage(this.previous, elapsed);
            this.samples.record(this.phase, elapsed);
        }
    }
}
