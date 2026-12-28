package net.fly.adrenaline.natives;

import java.lang.ref.Reference;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.fly.adrenaline.worldgen.AdrenalineNormalNoiseNativeAccess;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

public final class NativeGeodeSampler {

    private NativeGeodeSampler() {
    }

    public static int filter(NormalNoise noise, int x, int y, int z, int size, double multiplier, double threshold, int[] points, int[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.GEODE) || !(noise instanceof AdrenalineNormalNoiseNativeAccess access)) {
            return -1;
        }
        PerlinNativeSampler.Data first = access.adrenaline$getFirstNativeData();
        PerlinNativeSampler.Data second = access.adrenaline$getSecondNativeData();
        if (!first.available() || !second.available()) {
            return -1;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.GEODE);
        try {
            int result = filter0(first.address(), first.octaves(), second.address(), second.octaves(), access.adrenaline$getNativeValueFactor(),
                x, y, z, size, multiplier, threshold, points, output);
            if (result >= 0) NativeRuntimeStats.recordGroup(NativeGroups.GEODE);
            return result;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.GEODE, exception);
            return -1;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.GEODE, startedNanos);
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
        }
    }

    private static native int filter0(long first, int firstCount, long second, int secondCount, double factor,
                                      int x, int y, int z, int size, double multiplier, double threshold, int[] points, int[] output);
}
