package net.fly.adrenaline.natives;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;

public final class NativeAquiferSampler {

    private NativeAquiferSampler() {
    }

    public static boolean evaluate(double[] densityValues, double[] barrierValues, long[] candidates, int[] fluidLevels, byte[] fluidTypes,
                                   int globalFluidLevel, byte globalFluidType, int baseY, int cellWidth, int cellHeight, int[] deferredIndices, int deferredCount, byte[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_FINAL);
        try {
            return NativeRuntimeStats.record(Feature.AQUIFER, evaluate0(densityValues, barrierValues, candidates, fluidLevels, fluidTypes, globalFluidLevel, globalFluidType, baseY, cellWidth, cellHeight, deferredIndices, deferredCount, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_FINAL, startedNanos);
        }
    }

    public static boolean locate(double[] densityValues, byte[] globalMaterials, long[] candidates, short[] packedLocations,
                                 int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ,
                                 int baseX, int baseY, int baseZ, int cellWidth, int cellHeight) {
        if (!AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_LOCATE);
        try {
            return NativeRuntimeStats.record(Feature.AQUIFER, locate0(densityValues, globalMaterials, candidates, packedLocations,
                minGridX, minGridY, minGridZ, gridSizeX, gridSizeZ, baseX, baseY, baseZ, cellWidth, cellHeight));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_LOCATE, startedNanos);
        }
    }

    public static boolean prepare(double[] densityValues, long[] candidates, short[] packedLocations, int[] fluidLevels, byte[] fluidTypes, int globalFluidLevel, byte globalFluidType,
                                  int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ,
                                  int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, int[] deferredIndices, int[] deferredCount, byte[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_PREPARE);
        try {
            return NativeRuntimeStats.record(Feature.AQUIFER, prepare0(densityValues, candidates, packedLocations, fluidLevels, fluidTypes, globalFluidLevel, globalFluidType,
                minGridX, minGridY, minGridZ, gridSizeX, gridSizeZ, baseX, baseY, baseZ, cellWidth, cellHeight, deferredIndices, deferredCount, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_PREPARE, startedNanos);
        }
    }

    public static ByteBuffer createContext(short[] packedLocations, int[] fluidLevels, byte[] fluidTypes,
                                           int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ) {
        if (!AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return null;
        }
        try {
            int bytes = contextBytes0(packedLocations.length);
            if (bytes <= 0) {
                return null;
            }
            ByteBuffer context = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
            long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_CONTEXT);
            try {
                return NativeRuntimeStats.record(Feature.AQUIFER, createContext0(context, packedLocations, fluidLevels, fluidTypes, minGridX, minGridY, minGridZ, gridSizeX, gridSizeZ))
                    ? context : null;
            } finally {
                NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_CONTEXT, startedNanos);
            }
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return null;
        }
    }

    public static boolean prepareContext(ByteBuffer context, double[] densityValues, long[] candidates, int globalFluidLevel, byte globalFluidType,
                                         int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, int[] deferredIndices, int[] deferredCount, byte[] output) {
        if (deferredCount == null || deferredCount.length == 0 || !AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_PREPARE);
        try {
            int count = prepareContextResult0(context, densityValues, candidates, globalFluidLevel, globalFluidType,
                baseX, baseY, baseZ, cellWidth, cellHeight, deferredIndices, output);
            if (count < 0) {
                return false;
            }
            deferredCount[0] = count;
            return NativeRuntimeStats.record(Feature.AQUIFER, true);
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_PREPARE, startedNanos);
        }
    }

    public static boolean classify(double[] densityValues, byte[] globalMaterials, long[] candidates, int[] fluidLevels, byte[] fluidTypes,
                                   int baseY, int cellWidth, int cellHeight, byte[] output) {
        if (!AdrenalineNatives.isAvailable(Feature.AQUIFER)) {
            return false;
        }
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.AQUIFER_CLASSIFY);
        try {
            return NativeRuntimeStats.record(Feature.AQUIFER, classify0(densityValues, globalMaterials, candidates, fluidLevels, fluidTypes, baseY, cellWidth, cellHeight, output));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.AQUIFER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.AQUIFER_CLASSIFY, startedNanos);
        }
    }

    private static native boolean evaluate0(double[] densityValues, double[] barrierValues, long[] candidates, int[] fluidLevels, byte[] fluidTypes,
                                            int globalFluidLevel, byte globalFluidType, int baseY, int cellWidth, int cellHeight, int[] deferredIndices, int deferredCount, byte[] output);

    private static native boolean locate0(double[] densityValues, byte[] globalMaterials, long[] candidates, short[] packedLocations,
                                          int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ,
                                          int baseX, int baseY, int baseZ, int cellWidth, int cellHeight);

    private static native boolean prepare0(double[] densityValues, long[] candidates, short[] packedLocations, int[] fluidLevels, byte[] fluidTypes, int globalFluidLevel, byte globalFluidType,
                                           int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ,
                                           int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, int[] deferredIndices, int[] deferredCount, byte[] output);

    private static native boolean classify0(double[] densityValues, byte[] globalMaterials, long[] candidates, int[] fluidLevels, byte[] fluidTypes,
                                            int baseY, int cellWidth, int cellHeight, byte[] output);

    private static native int contextBytes0(int count);

    private static native boolean createContext0(ByteBuffer context, short[] packedLocations, int[] fluidLevels, byte[] fluidTypes,
                                                int minGridX, int minGridY, int minGridZ, int gridSizeX, int gridSizeZ);

    private static native int prepareContextResult0(ByteBuffer context, double[] densityValues, long[] candidates, int globalFluidLevel, byte globalFluidType,
                                                    int baseX, int baseY, int baseZ, int cellWidth, int cellHeight, int[] deferredIndices, byte[] output);
}
