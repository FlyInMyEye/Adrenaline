package net.fly.adrenaline.natives;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class PerlinNativeSampler {

    private PerlinNativeSampler() {
    }

    public static boolean sample(Data first, Data second, double valueFactor, double x, double y, double z, double yStep, int count, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.PERLIN) || !first.available() || !second.available()) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.PERLIN);
        try {
            return NativeRuntimeStats.record(Feature.PERLIN, sample0(first.address, first.octaves, second.address, second.octaves, valueFactor, x, y, z, yStep, count, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.PERLIN, exception);
            return false;
        } finally {
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.PERLIN, startedNanos);
        }
    }

    private static native boolean sample0(long firstAddress, int firstOctaves, long secondAddress, int secondOctaves, double valueFactor, double x, double y, double z, double yStep, int count, double[] output);

    public static boolean sampleGrid(Data first, Data second, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.PERLIN) || !first.available() || !second.available()) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.PERLIN);
        try {
            return NativeRuntimeStats.record(Feature.PERLIN, sampleGrid0(first.address, first.octaves, second.address, second.octaves, valueFactor, x, y, z, xStep, yStep, zStep, xCount, yCount, zCount, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.PERLIN, exception);
            return false;
        } finally {
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.PERLIN, startedNanos);
        }
    }

    private static native boolean sampleGrid0(long firstAddress, int firstOctaves, long secondAddress, int secondOctaves, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, double[] output);

    public static boolean sampleApproximateGrid(Data first, Data second, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.PERLIN) || !first.available() || !second.available()) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.PERLIN);
        try {
            return NativeRuntimeStats.record(Feature.PERLIN, sampleApproximateGrid0(first.address, first.octaves, second.address, second.octaves, valueFactor, x, y, z, xStep, yStep, zStep, xCount, yCount, zCount, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.PERLIN, exception);
            return false;
        } finally {
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.PERLIN, startedNanos);
        }
    }

    private static native boolean sampleApproximateGrid0(long firstAddress, int firstOctaves, long secondAddress, int secondOctaves, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, double[] output);

    public static boolean sampleApproximateGridFloat(Data first, Data second, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, float[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.PERLIN) || !first.available() || !second.available()) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.PERLIN);
        try {
            return NativeRuntimeStats.record(Feature.PERLIN, sampleApproximateGridFloat0(first.address, first.octaves, second.address, second.octaves, valueFactor, x, y, z, xStep, yStep, zStep, xCount, yCount, zCount, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.PERLIN, exception);
            return false;
        } finally {
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.PERLIN, startedNanos);
        }
    }

    private static native boolean sampleApproximateGridFloat0(long firstAddress, int firstOctaves, long secondAddress, int secondOctaves, double valueFactor, double x, double y, double z, double xStep, double yStep, double zStep, int xCount, int yCount, int zCount, float[] output);

    private static native long address0(ByteBuffer packed);

    public static int dataBytes(int octaves) {
        if (octaves < 0) throw new IllegalArgumentException("Negative octave count");
        return Math.addExact(16, Math.multiplyExact(octaves, 289));
    }

    public static Data unavailable() {
        return Data.UNAVAILABLE;
    }

    public static Data create(ByteBuffer packed, int octaves) {
        if (!AdrenalineNatives.isAvailable(Feature.NOISE_DATA)) return Data.UNAVAILABLE;
        try {
            if (!packed.isDirect() || packed.order() != ByteOrder.nativeOrder() || packed.capacity() < dataBytes(octaves)) {
                throw new IllegalArgumentException("Invalid packed noise data");
            }
            return new Data(packed, octaves, address0(packed));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.NOISE_DATA, exception);
            return Data.UNAVAILABLE;
        }
    }

    public static final class Data {
        private static final Data UNAVAILABLE = new Data(null, 0, 0L);
        private final ByteBuffer packed;
        private final int octaves;
        private final long address;

        private Data(ByteBuffer packed, int octaves, long address) {
            this.packed = packed;
            this.octaves = octaves;
            this.address = address;
        }

        public long address() {
            return this.address;
        }

        public int octaves() {
            return this.octaves;
        }

        public boolean available() {
            return this.address != 0L;
        }
    }
}
