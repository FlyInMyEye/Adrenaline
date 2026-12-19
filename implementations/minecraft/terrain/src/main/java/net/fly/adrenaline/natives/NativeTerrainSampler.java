package net.fly.adrenaline.natives;

import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeTerrainSampler {

    private NativeTerrainSampler() {
    }

    public static int fillCell(byte[] materials, double[] toggle, int x, int y, int z, int[] ids, long[] updates, int[] positions) {
        if (!AdrenalineNatives.isAvailable(Feature.TERRAIN)) return -1;
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.TERRAIN);
        try {
            int count = fillCell0(materials, toggle, x, y, z, ids, updates, positions);
            NativeRuntimeStats.record(Feature.TERRAIN, count >= 0);
            return count;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.TERRAIN, exception);
            return -1;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.TERRAIN, startedNanos);
        }
    }

    private static native int fillCell0(byte[] materials, double[] toggle, int x, int y, int z, int[] ids, long[] updates, int[] positions);
}
