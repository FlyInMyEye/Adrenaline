package net.fly.adrenaline.worldgen;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.IdentityHashMap;
import net.fly.adrenaline.BuildConfig;
import net.fly.adrenaline.config.ConfigRuntime;
import net.fly.adrenaline.natives.NativeDensitySampler;
import net.fly.adrenaline.natives.NativeRuntimeStats;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

public record NativeSliceLattice(boolean perlin, boolean blended, double[][] values) {

    private static final ThreadLocal<Workspace> WORKSPACE = ThreadLocal.withInitial(Workspace::new);

    public double[][] current(boolean nativePerlin, boolean nativeBlended) {
        return perlin == (nativePerlin && !ConfigRuntime.approximateNativePerlinEnabled()) && blended == nativeBlended ? values : null;
    }

    boolean accepts(DensityFunction source) {
        return source instanceof AdrenalineNoiseFunctionAccess ? perlin
            : blended && source.getClass() == BlendedNoise.class && source instanceof AdrenalineBlendedNoiseAccess;
    }

    public static NativeSliceLattice evaluate(CellDensityEvaluator[] evaluators, NoiseChunk owner, PerlinSectionCache sections,
                                               int x, int y, int z, int width, int height, int stepXz, int stepY) {
        long count = (long) width * width * height;
        NativeSliceLattice lattice = new NativeSliceLattice(ConfigRuntime.nativePerlinBatchingEnabled() && !ConfigRuntime.approximateNativePerlinEnabled(),
            ConfigRuntime.nativeBlendedNoiseEnabled(), new double[evaluators.length][]);
        if (count <= 0 || count > 1280) {
            return lattice;
        }
        Workspace workspace = WORKSPACE.get();
        if (workspace.busy) {
            return lattice;
        }
        workspace.busy = true;
        try {
            for (CellDensityEvaluator evaluator : evaluators) {
                if (evaluator instanceof NativeCellDensityEvaluator compiled) {
                    compiled.program().collectLatticeInputs(workspace.shared);
                }
            }
            for (int i = 0; i < evaluators.length; i++) {
                if (!(evaluators[i] instanceof NativeCellDensityEvaluator evaluator)) continue;
                NativeDensityProgram program = evaluator.program();
                workspace.reset(program.inputCount(), (int) count);
                if (!program.prepareLattice(lattice, workspace, owner, sections, x, y, z, width, height, stepXz)) continue;
                double[] output = new double[(int) count];
                if (NativeDensitySampler.evaluateLattice(program, workspace.inputs, workspace.plan, x, y, z, width, height, stepXz, stepY, output)) {
                    workspace.recordGroup();
                    lattice.values[i] = output;
                }
            }
            return lattice;
        } finally {
            workspace.clear();
        }
    }

    static boolean evaluateSlice(NativeDensityProgram program, DensityFunction.ContextProvider provider, double[] output,
                                 int x, int y, int z, int step) {
        Workspace workspace = program.hasColumnGroup() && NativeDensitySampler.canGroupNoise() ? WORKSPACE.get() : null;
        if (workspace == null || workspace.busy) {
            return program.prepareSlice(provider, output.length, null)
                && NativeDensitySampler.evaluateSlice(program, x, y, z, step, output);
        }
        workspace.busy = true;
        try {
            workspace.resetPlan();
            if (!program.prepareSlice(provider, output.length, workspace)) return false;
            if (workspace.plan.position() > 0) {
                if (NativeDensitySampler.evaluateLattice(program, program.inputValues(), workspace.plan, x, y, z, 1, output.length, 1, step, output)) {
                    workspace.recordGroup();
                    return true;
                }
                program.restoreColumnInputs(provider, output.length);
            }
            return NativeDensitySampler.evaluateSlice(program, x, y, z, step, output);
        } finally {
            workspace.clear();
        }
    }

    static final class Workspace {
        private static final int MAX_INPUTS = NativeDensityProgramCompiler.MAX_INPUTS;
        private static final int MAX_ENTRY_BYTES = 2 + 8 * Long.BYTES;
        final IdentityHashMap<DensityFunction, Boolean> shared = new IdentityHashMap<>();
        final ByteBuffer plan = ByteBuffer.allocateDirect(MAX_INPUTS * MAX_ENTRY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        private final Object[] keepAlive = new Object[MAX_INPUTS * 2];
        private int references;
        private boolean busy;
        private boolean groupedPerlin;
        private boolean groupedBlended;
        ByteBuffer inputs;
        private double[] scratch;

        private void reset(int inputCount, int size) {
            int bytes = inputCount * size * Double.BYTES;
            if (inputs == null || inputs.capacity() < bytes) {
                inputs = ByteBuffer.allocateDirect(Math.max(Double.BYTES, bytes)).order(ByteOrder.LITTLE_ENDIAN);
            }
            resetPlan();
        }

        private void recordGroup() {
            if (BuildConfig.DEBUG && plan.position() > 0) NativeRuntimeStats.recordNoiseGroup(groupedPerlin, groupedBlended);
        }

        private void resetPlan() {
            if (BuildConfig.DEBUG) {
                groupedPerlin = false;
                groupedBlended = false;
            }
            plan.clear();
            Arrays.fill(keepAlive, 0, references, null);
            references = 0;
        }

        private void clear() {
            shared.clear();
            resetPlan();
            busy = false;
        }

        boolean sample(DensityFunction source, PerlinSectionCache sections, int slot, int count, int x, int y, int z) {
            if (NativeDensitySampler.canGroupNoise() && Boolean.FALSE.equals(shared.get(source))) return group(source, slot, x, y, z);
            if (scratch == null || scratch.length != count) scratch = new double[count];
            boolean filled = source instanceof AdrenalineNoiseFunctionAccess noise
                ? sections.fillGrid(source, noise.adrenaline$getNoise(), noise.adrenaline$getXzScale(), noise.adrenaline$getYScale(), scratch)
                : sections.fillGrid((BlendedNoise) source, scratch);
            if (!filled) return false;
            for (int j = 0; j < count; j++) inputs.putDouble((slot * count + j) * Double.BYTES, scratch[j]);
            return true;
        }

        boolean groupColumn(DensityFunction source, int slot, int x, int y, int z) {
            boolean enabled = source instanceof AdrenalineNoiseFunctionAccess
                ? ConfigRuntime.nativePerlinBatchingEnabled() && !ConfigRuntime.approximateNativePerlinEnabled()
                : ConfigRuntime.nativeBlendedNoiseEnabled();
            return enabled && group(source, slot, x, y, z);
        }

        private boolean group(DensityFunction source, int slot, int x, int y, int z) {
            if (source instanceof AdrenalineNoiseFunctionAccess noise) {
                var normal = noise.adrenaline$getNoise();
                if (!(normal instanceof AdrenalineNormalNoiseNativeAccess access)) return false;
                var first = access.adrenaline$getFirstNativeData();
                var second = access.adrenaline$getSecondNativeData();
                if (!first.available() || !second.available()) return false;
                double xzScale = noise.adrenaline$getXzScale();
                double yScale = noise.adrenaline$getYScale();
                double expected = PerlinBatching.sampleVanilla(normal, x * xzScale, y * yScale, z * xzScale);
                if (BuildConfig.DEBUG) groupedPerlin = true;
                keepAlive[references++] = first;
                keepAlive[references++] = second;
                plan.put((byte) slot).put(NativeDensityProgram.NOISE)
                    .putLong(first.address()).putInt(first.octaves()).putLong(second.address()).putInt(second.octaves())
                    .putDouble(access.adrenaline$getNativeValueFactor()).putDouble(xzScale).putDouble(yScale).putDouble(expected);
            } else if (source.getClass() == BlendedNoise.class && source instanceof AdrenalineBlendedNoiseAccess blended) {
                var data = blended.adrenaline$getNativeData();
                if (!data.available()) return false;
                if (BuildConfig.DEBUG) groupedBlended = true;
                keepAlive[references++] = data;
                plan.put((byte) slot).put(NativeDensityProgram.BLENDED_NOISE)
                    .putLong(data.min().address()).putLong(data.max().address()).putLong(data.main().address())
                    .putDouble(data.xzMultiplier()).putDouble(data.yMultiplier()).putDouble(data.xzFactor())
                    .putDouble(data.yFactor()).putDouble(data.smearScaleMultiplier());
            } else {
                return false;
            }
            return true;
        }
    }
}
