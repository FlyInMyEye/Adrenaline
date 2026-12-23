package net.fly.adrenaline.natives;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.fly.adrenaline.worldgen.NativeDensityProgram;

public final class NativeDensitySampler {

    private static volatile boolean airColumnAvailable = true;

    private NativeDensitySampler() {
    }

    public static int firstAirCell(NativeDensityProgram program, double[] leftNear, double[] leftFar,
                                   double[] rightNear, double[] rightFar, int firstDryCell, int cellCountY) {
        if (firstDryCell >= cellCountY || !airColumnAvailable || !AdrenalineNatives.isAvailable(Feature.DENSITY)) {
            return cellCountY;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AIR_BOUNDS);
        try {
            int value = firstAirCell0(program.bytecode(), program.length(), leftNear, leftFar, rightNear, rightFar, firstDryCell, cellCountY);
            NativeRuntimeStats.record(Feature.DENSITY, true);
            return value;
        } catch (UnsatisfiedLinkError missing) {
            airColumnAvailable = false;
            return cellCountY;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AIR_BOUNDS, startedNanos);
            Reference.reachabilityFence(program);
        }
    }

    public static boolean evaluate(NativeDensityProgram program, int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.DENSITY)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.DENSITY);
        try {
            if (program.inputCount() > 0) {
                return NativeRuntimeStats.record(Feature.DENSITY, program.inputValues() != null && evaluateWithInputs0(program.bytecode(), program.length(), program.inputValues(), program.inputCount(), baseX, baseY, baseZ, cellWidth, cellHeight, output));
            }
            return NativeRuntimeStats.record(Feature.DENSITY, evaluate0(program.bytecode(), program.length(), baseX, baseY, baseZ, cellWidth, cellHeight, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.DENSITY, exception);
            return false;
        } finally {
            Reference.reachabilityFence(program);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.DENSITY, startedNanos);
        }
    }

    public static int preliminarySurfaceLevel(NativeDensityProgram program, int x, int z, int minY, int maxY, int step) {
        if (!AdrenalineNatives.isAvailable(Feature.DENSITY)) {
            return Integer.MIN_VALUE;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.DENSITY);
        try {
            int value = preliminarySurfaceLevel0(program.bytecode(), program.length(), program.inputValues(), program.inputCount(), program.columnCacheCount(), x, z, minY, maxY, step);
            NativeRuntimeStats.record(Feature.DENSITY, value != Integer.MIN_VALUE);
            return value;
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.DENSITY, exception);
            return Integer.MIN_VALUE;
        } finally {
            Reference.reachabilityFence(program);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.DENSITY, startedNanos);
        }
    }

    public static boolean canGroupNoise() {
        return AdrenalineNatives.isAvailable(Feature.NOISE_GROUP);
    }

    public static boolean canBatchNoise() {
        return AdrenalineNatives.isAvailable(Feature.NOISE_BATCH) && canGroupNoise();
    }

    public static long evaluateGroup(ByteBuffer[] programs, ByteBuffer[] inputs, ByteBuffer[] plans,
                                     int[] lengths, double[][] output, int first, int count,
                                     int x, int y, int z, int width, int height, int stepXz, int stepY) {
        if (!canBatchNoise() || !AdrenalineNatives.isAvailable(Feature.DENSITY)) return 0;
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.LATTICE);
        try {
            return evaluateLatticeGroup0(programs, inputs, plans, lengths, output, first, count,
                x, y, z, stepXz, stepY, width, height);
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.NOISE_BATCH, exception);
            return 0;
        } finally {
            Reference.reachabilityFence(programs);
            Reference.reachabilityFence(inputs);
            Reference.reachabilityFence(plans);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.LATTICE, startedNanos);
        }
    }

    public static boolean evaluateLattice(NativeDensityProgram program, ByteBuffer inputs, ByteBuffer plan, int x, int y, int z,
                                          int width, int height, int stepXz, int stepY, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.DENSITY)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.LATTICE);
        boolean grouped = plan.position() > 0;
        try {
            if (grouped) {
                return evaluateGroupedLattice0(program.bytecode(), program.length(), inputs, program.inputCount(),
                    x, y, z, stepXz, stepY, width, height, output, plan, plan.position());
            }
            return NativeRuntimeStats.record(Feature.DENSITY, evaluateLattice0(program.bytecode(), program.length(), inputs, program.inputCount(), x, y, z, stepXz, stepY, width, height, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(grouped ? Feature.NOISE_GROUP : Feature.DENSITY, exception);
            return false;
        } finally {
            Reference.reachabilityFence(program);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.LATTICE, startedNanos);
        }
    }

    public static boolean evaluateSlice(NativeDensityProgram program, int x, int y, int z, int step, double[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.DENSITY)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.DENSITY);
        try {
            return NativeRuntimeStats.record(Feature.DENSITY, evaluateSlice0(program.bytecode(), program.length(), program.inputValues(), program.inputCount(), x, y, z, step, output.length, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.DENSITY, exception);
            return false;
        } finally {
            Reference.reachabilityFence(program);
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.DENSITY, startedNanos);
        }
    }

    private static native int firstAirCell0(ByteBuffer program, int length, double[] leftNear, double[] leftFar,
                                            double[] rightNear, double[] rightFar, int firstDryCell, int cellCountY);

    private static native long evaluateLatticeGroup0(ByteBuffer[] programs, ByteBuffer[] inputs, ByteBuffer[] plans,
                                                    int[] lengths, double[][] output, int first, int count,
                                                    int x, int y, int z, int stepXz, int stepY, int width, int height);

    private static native boolean evaluateGroupedLattice0(ByteBuffer program, int length, ByteBuffer inputs, int inputCount, int x, int y, int z, int stepXz, int stepY, int width, int height, double[] output, ByteBuffer plan, int planLength);

    private static native boolean evaluateLattice0(ByteBuffer program, int length, ByteBuffer inputs, int inputCount, int x, int y, int z, int stepXz, int stepY, int width, int height, double[] output);

    private static native boolean evaluateSlice0(ByteBuffer program, int length, ByteBuffer inputs, int inputCount, int x, int y, int z, int step, int count, double[] output);

    private static native int preliminarySurfaceLevel0(ByteBuffer program, int length, ByteBuffer inputs, int inputCount, int cacheCount, int x, int z, int minY, int maxY, int step);
    private static native boolean evaluate0(ByteBuffer program, int length, int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, double[] output);
    private static native boolean evaluateWithInputs0(ByteBuffer program, int length, ByteBuffer inputs, int inputCount, int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, double[] output);
}
