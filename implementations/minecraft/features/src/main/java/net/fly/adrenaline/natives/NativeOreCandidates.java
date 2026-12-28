package net.fly.adrenaline.natives;

import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeOreCandidates {
    private NativeOreCandidates() {}

    public static int generate(double[] spheres, int minX, int minY, int minZ, int width, int height, int buildMin, int buildMax, int[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.ORE_CANDIDATES)) return -1;
        long started = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.ORE_CANDIDATES);
        try {
            int result = generate0(spheres, minX, minY, minZ, width, height, buildMin, buildMax, output);
            NativeRuntimeStats.record(Feature.ORE_CANDIDATES, result >= 0);
            return result;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.ORE_CANDIDATES, exception);
            return -1;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.ORE_CANDIDATES, started);
        }
    }

    private static native int generate0(double[] spheres, int minX, int minY, int minZ, int width, int height, int buildMin, int buildMax, int[] output);
}
