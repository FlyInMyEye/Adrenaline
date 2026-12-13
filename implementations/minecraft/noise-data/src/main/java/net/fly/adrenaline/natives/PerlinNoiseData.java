package net.fly.adrenaline.natives;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.fly.adrenaline.mixin.levelgen.AdrenalineMixinImprovedNoiseAccess;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

public final class PerlinNoiseData {

    private PerlinNoiseData() {
    }

    public static PerlinNativeSampler.Data create(ImprovedNoise[] noiseLevels, DoubleList amplitudes, double lowestFreqValueFactor, double lowestFreqInputFactor) {
        if (!AdrenalineNatives.isAvailable(Feature.NOISE_DATA)) {
            return PerlinNativeSampler.unavailable();
        }
        try {
            int octaves = noiseLevels.length;
            ByteBuffer packed = ByteBuffer.allocateDirect(PerlinNativeSampler.dataBytes(octaves)).order(ByteOrder.nativeOrder());
            packed.putDouble(lowestFreqValueFactor);
            packed.putDouble(lowestFreqInputFactor);
            for (int i = 0; i < octaves; i++) {
                packed.putDouble(amplitudes.getDouble(i));
            }
            for (int i = 0; i < octaves; i++) {
                ImprovedNoise noise = noiseLevels[i];
                if (noise == null) {
                    packed.putDouble(0.0D);
                    packed.putDouble(0.0D);
                    packed.putDouble(0.0D);
                } else {
                    AdrenalineMixinImprovedNoiseAccess access = (AdrenalineMixinImprovedNoiseAccess) (Object) noise;
                    packed.putDouble(access.adrenaline$getXo());
                    packed.putDouble(access.adrenaline$getYo());
                    packed.putDouble(access.adrenaline$getZo());
                }
            }
            for (int i = 0; i < octaves; i++) {
                packed.put((byte) (noiseLevels[i] == null ? 0 : 1));
            }
            for (int i = 0; i < octaves; i++) {
                ImprovedNoise noise = noiseLevels[i];
                if (noise == null) {
                    for (int index = 0; index < 256; index++) {
                        packed.put((byte) 0);
                    }
                } else {
                    packed.put(((AdrenalineMixinImprovedNoiseAccess) (Object) noise).adrenaline$getPermutation());
                }
            }
            packed.clear();
            return PerlinNativeSampler.create(packed, octaves);
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.NOISE_DATA, exception);
            return PerlinNativeSampler.unavailable();
        }
    }
}
