package net.fly.adrenaline.natives;

import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeOreBounds {
    private NativeOreBounds() {}

    public static int test(long[] heights, int bits, int minX, int maxX, int minZ, int maxZ, int minimum) {
        if (!AdrenalineNatives.isAvailable(Feature.ORE_BOUNDS)) return -1;
        long started = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.ORE_BOUNDS);
        try {
            int result = test0(heights, bits, minX, maxX, minZ, maxZ, minimum);
            NativeRuntimeStats.record(Feature.ORE_BOUNDS, result >= 0);
            return result;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.ORE_BOUNDS, exception);
            return -1;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.ORE_BOUNDS, started);
        }
    }

    private static native int test0(long[] heights, int bits, int minX, int maxX, int minZ, int maxZ, int minimum);
}
