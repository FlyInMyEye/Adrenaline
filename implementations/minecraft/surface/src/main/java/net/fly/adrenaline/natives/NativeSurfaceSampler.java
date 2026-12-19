package net.fly.adrenaline.natives;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.fly.adrenaline.worldgen.NativeSurfaceProgram;

public final class NativeSurfaceSampler {

    private NativeSurfaceSampler() {
    }

    public static boolean available() {
        return AdrenalineNatives.isAvailable(Feature.SURFACE);
    }

    public static int column(NativeSurfaceProgram program, ByteBuffer output, long outputAddress, ByteBuffer cache, long cacheAddress,
                             int count, int x, int z, int y, int above, int below, int water, int depth, int minimum,
                             double secondary, int biome, int available, int steep, int temperature,
                             int temperatureX, int temperatureY, int temperatureZ) {
        if (!available() || program.address() == 0L || outputAddress == 0L || cacheAddress == 0L) {
            return -1;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.SURFACE);
        try {
            int result = columnValues6(program.address(), program.length(), outputAddress, cacheAddress, count, x, z,
                y, above, below, water, depth, minimum, secondary, biome, available, steep, temperature,
                temperatureX, temperatureY, temperatureZ);
            NativeRuntimeStats.record(Feature.SURFACE, result >= 0);
            return result;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.SURFACE, exception);
            return -1;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.SURFACE, startedNanos);
            Reference.reachabilityFence(output);
            Reference.reachabilityFence(cache);
            Reference.reachabilityFence(program);
        }
    }

    public static long address(ByteBuffer buffer) {
        if (!available()) {
            return 0L;
        }
        try {
            return address0(buffer);
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.SURFACE, exception);
            return 0L;
        }
    }

    private static native long address0(ByteBuffer buffer);
    private static native int columnValues6(long programAddress, int programLength, long outputAddress, long cacheAddress,
                                            int count, int x, int z, int y, int above, int below, int water, int depth, int minimum,
                                            double secondary, int biome, int available, int steep, int temperature,
                                            int temperatureX, int temperatureY, int temperatureZ);
}
