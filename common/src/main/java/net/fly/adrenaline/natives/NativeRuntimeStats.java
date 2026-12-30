package net.fly.adrenaline.natives;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeRuntimeStats {

    private static final int SAMPLE_MASK = 255;
    private static final Stage[] STAGES = Stage.values();
    private static final ThreadLocal<WorkerSamples> WORKER_SAMPLES = ThreadLocal.withInitial(WorkerSamples::new);

    private NativeRuntimeStats() {
    }

    public static boolean record(Feature feature, boolean success) {
        if (BuildConfig.DEBUG && success) {
            StageTimer timer = WORKER_SAMPLES.get().timer;
            if (timer != null) timer.groups.record(feature);
        }
        return success;
    }

    public static void recordNoiseGroup(boolean perlin, boolean blended) {
        if (!BuildConfig.DEBUG) return;
        StageTimer timer = WORKER_SAMPLES.get().timer;
        if (timer != null) timer.groups.recordNoiseGroup(perlin, blended);
    }

    public static void recordGroup(NativeGroup group) {
        if (!BuildConfig.DEBUG) return;
        StageTimer timer = WORKER_SAMPLES.get().timer;
        if (timer != null) timer.groups.recordGroup(group);
    }

    public static long begin(Stage stage) {
        if (!BuildConfig.DEBUG) {
            return 0L;
        }
        if (stage.sampleMask == 0) return System.nanoTime();
        int count = ++WORKER_SAMPLES.get().counters[stage.ordinal()];
        if (((count ^ (count >>> 8)) & stage.sampleMask) != 0) {
            return 0L;
        }
        return System.nanoTime();
    }

    public static void end(Stage stage, long startedNanos) {
        if (startedNanos == 0L) {
            return;
        }
        long elapsed = System.nanoTime() - startedNanos;
        long weight = stage.sampleMask + 1L;
        WorkerSamples worker = WORKER_SAMPLES.get();
        if (worker.timer != null) {
            worker.nanos += elapsed * weight;
        }
        stage.samples.increment();
        stage.estimatedCalls.add(weight);
        stage.nanos.add(elapsed);
    }

    public static <T> Supplier<T> wrapStageTask(Supplier<T> task) {
        if (!BuildConfig.DEBUG) {
            return task;
        }
        StageTimer timer = WORKER_SAMPLES.get().timer;
        return timer == null ? task : () -> timer.run(task);
    }

    public static StageTimer suspendStage() {
        if (!BuildConfig.DEBUG) return null;
        WorkerSamples worker = WORKER_SAMPLES.get();
        StageTimer previous = worker.timer;
        worker.timer = null;
        return previous;
    }

    public static void resumeStage(StageTimer previous, long excludedNanos) {
        if (!BuildConfig.DEBUG) return;
        WORKER_SAMPLES.get().timer = previous;
        if (previous != null) previous.excludedNanos.addAndGet(excludedNanos);
    }

    public static String summary() {
        if (!BuildConfig.DEBUG) {
            return "Native runtime stats are only available in debug builds.";
        }
        StringBuilder result = new StringBuilder("Native stages (lattice and structure density exact, others 1/256 sampled): ");
        boolean hasSamples = false;
        for (Stage stage : STAGES) {
            long samples = stage.samples.sum();
            if (samples == 0L) {
                continue;
            }
            if (hasSamples) {
                result.append("; ");
            }
            double averageMicros = stage.nanos.sum() / (double) samples / 1_000.0D;
            result.append(stage.name).append(' ')
                .append(stage.estimatedCalls.sum()).append(" calls, avg ")
                .append(String.format(Locale.ROOT, "%.2f", averageMicros)).append(" us");
            hasSamples = true;
        }
        return hasSamples ? result.toString() : "Native stages have not run yet.";
    }

    public enum Stage {
        PERLIN("Perlin"),
        DENSITY("Density"),
        LATTICE("Slice lattice", 0),
        AQUIFER_PREPARE("Aquifer prepare"),
        AQUIFER_FINAL("Aquifer final"),
        CLIMATE("Climate"),
        SURFACE("Surface"),
        GEODE("Geode"),
        ORE_BOUNDS("Ore height checks"),
        ORE_CANDIDATES("Ore candidates"),
        FEATURE_PROGRAM("Feature programs"),
        AIR_BOUNDS("Air bounds"),
        AQUIFER_LOCATE("Aquifer locate"),
        AQUIFER_CLASSIFY("Aquifer classify"),
        AQUIFER_CONTEXT("Aquifer context"),
        TERRAIN("Section materials"),
        BEARDIFIER("Structure density", 0);

        private final String name;
        private final int sampleMask;
        private final LongAdder samples = new LongAdder();
        private final LongAdder estimatedCalls = new LongAdder();
        private final LongAdder nanos = new LongAdder();

        Stage(String name) {
            this(name, SAMPLE_MASK);
        }

        Stage(String name, int sampleMask) {
            this.name = name;
            this.sampleMask = sampleMask;
        }
    }

    public static final class StageTimer {
        private final AtomicLong sampledNanos = new AtomicLong();
        private final AtomicLong excludedNanos = new AtomicLong();
        private final NativeGroupStats groups;

        public StageTimer(NativeGroupStats groups) {
            this.groups = groups;
        }

        public <T> T run(Supplier<T> task) {
            WorkerSamples worker = WORKER_SAMPLES.get();
            StageTimer previous = worker.timer;
            if (previous == this) {
                return task.get();
            }
            long previousNanos = worker.nanos;
            worker.timer = this;
            worker.nanos = 0L;
            try {
                return task.get();
            } finally {
                long nanos = worker.nanos;
                worker.nanos = previousNanos;
                worker.timer = previous;
                if (nanos != 0L) {
                    sampledNanos.addAndGet(nanos);
                }
            }
        }

        public long estimatedNanos() {
            return sampledNanos.get();
        }

        public long excludedNanos() {
            return excludedNanos.get();
        }
    }

    private static final class WorkerSamples {
        private final int[] counters = new int[STAGES.length];
        private StageTimer timer;
        private long nanos;
    }
}
