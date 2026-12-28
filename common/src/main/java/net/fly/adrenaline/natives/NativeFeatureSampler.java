package net.fly.adrenaline.natives;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeFeatureSampler {
    private NativeFeatureSampler() {}

    public static int execute(NativeFeatureProgram program, ByteBuffer packet) {
        if (!AdrenalineNatives.isAvailable(Feature.FEATURE_PROGRAM)) return -1;
        long started = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.FEATURE_PROGRAM);
        try {
            int result = execute0(program.bytecode(), packet);
            if (result < 0 || result > 3) {
                AdrenalineNatives.disable(Feature.FEATURE_PROGRAM, new IllegalStateException("Native feature program rejected its input"));
                return -1;
            }
            NativeRuntimeStats.record(Feature.FEATURE_PROGRAM, true);
            return result;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.FEATURE_PROGRAM, exception);
            return -1;
        } finally {
            Reference.reachabilityFence(program);
            Reference.reachabilityFence(packet);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.FEATURE_PROGRAM, started);
        }
    }

    private static native int execute0(ByteBuffer program, ByteBuffer packet);
}
