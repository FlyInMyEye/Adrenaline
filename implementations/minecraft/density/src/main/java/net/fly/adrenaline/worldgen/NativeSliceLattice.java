package net.fly.adrenaline.worldgen;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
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
            new Batch(lattice, evaluators, workspace, owner, sections, x, y, z, width, height, stepXz, stepY).evaluate();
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

    private record LatticeBatch(int first, int size, LatticeBatch left, LatticeBatch right) {
        static List<LatticeBatch> plan(int count) {
            List<LatticeBatch> batches = new ArrayList<>();
            for (int first = 0; first < count;) {
                int size = Integer.highestOneBit(count - first);
                batches.add(create(first, size));
                first += size;
            }
            return batches;
        }

        private static LatticeBatch create(int first, int size) {
            return size == 1 ? new LatticeBatch(first, size, null, null)
                : new LatticeBatch(first, size, create(first, size / 2), create(first + size / 2, size / 2));
        }
    }

    private static final class Batch {
        private final NativeSliceLattice lattice;
        private final NativeDensityProgram[] programs;
        private final Workspace[] branches;
        private final ByteBuffer[] bytecode;
        private final ByteBuffer[] inputs;
        private final ByteBuffer[] plans;
        private final double[][] outputs;
        private final int[] lengths;
        private final boolean[] successful;
        private final int[] levels;
        private final NoiseChunk owner;
        private final PerlinSectionCache sections;
        private final int x, y, z, width, height, stepXz, stepY;

        Batch(NativeSliceLattice lattice, CellDensityEvaluator[] evaluators, Workspace workspace, NoiseChunk owner,
              PerlinSectionCache sections, int x, int y, int z, int width, int height, int stepXz, int stepY) {
            this.lattice = lattice;
            this.owner = owner;
            this.sections = sections;
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.stepXz = stepXz;
            this.stepY = stepY;
            int size = evaluators.length;
            this.programs = new NativeDensityProgram[size];
            this.bytecode = new ByteBuffer[size];
            this.inputs = new ByteBuffer[size];
            this.plans = new ByteBuffer[size];
            this.outputs = new double[size][];
            this.lengths = new int[size * 3];
            this.successful = new boolean[size];
            this.levels = new int[size];
            if (workspace.branches.length < size) workspace.branches = Arrays.copyOf(workspace.branches, size);
            this.branches = workspace.branches;
            Arrays.fill(this.levels, -1);
            for (int i = 0; i < size; i++) {
                if (!(evaluators[i] instanceof NativeCellDensityEvaluator evaluator)) continue;
                NativeDensityProgram program = evaluator.program();
                Workspace branch = this.branches[i];
                if (branch == null) this.branches[i] = branch = new Workspace(workspace.shared);
                branch.reset(program.inputCount(), width * width * height);
                if (!this.prepare(program, branch)) continue;
                this.programs[i] = program;
                this.bytecode[i] = program.bytecode();
                this.inputs[i] = branch.inputs;
                this.plans[i] = branch.plan;
                this.outputs[i] = new double[width * width * height];
                this.lengths[i * 3] = program.length();
                this.lengths[i * 3 + 1] = program.inputCount();
                this.lengths[i * 3 + 2] = branch.plan.position();
                if (branch.plan.position() > 0) this.levels[i] = 1;
            }
        }

        private boolean prepare(NativeDensityProgram program, Workspace branch) {
            return program.prepareLattice(this.lattice, branch, this.owner, this.sections,
                this.x, this.y, this.z, this.width, this.height, this.stepXz);
        }

        void evaluate() {
            for (LatticeBatch batch : LatticeBatch.plan(this.programs.length)) this.evaluate(batch);
            for (int i = 0; i < this.programs.length; i++) {
                if (this.programs[i] != null && this.levels[i] < 0) this.evaluateOne(i, true);
            }
            Reference.reachabilityFence(this.programs);
            Reference.reachabilityFence(this.branches);
        }

        private void evaluate(LatticeBatch group) {
            if (group.size() == 1) {
                if (this.levels[group.first()] == 1) this.evaluateOne(group.first(), true);
                return;
            }
            boolean complete = true;
            for (int i = group.first(); i < group.first() + group.size(); i++) complete &= this.levels[i] == 1;
            if (!complete || group.size() > Long.SIZE || !NativeDensitySampler.canBatchNoise()) {
                this.evaluate(group.left());
                this.evaluate(group.right());
                return;
            }
            long result = NativeDensitySampler.evaluateGroup(this.bytecode, this.inputs, this.plans, this.lengths,
                this.outputs, group.first(), group.size(), this.x, this.y, this.z, this.width, this.height, this.stepXz, this.stepY);
            for (int j = 0; j < group.size(); j++) {
                int i = group.first() + j;
                if ((result & (1L << j)) != 0) this.accept(i);
            }
            for (int i = group.first(); i < group.first() + group.size(); i++) {
                if (!this.successful[i]) this.evaluateOne(i, !NativeDensitySampler.canBatchNoise());
            }
        }

        private void accept(int i) {
            this.successful[i] = true;
            this.lattice.values[i] = this.outputs[i];
            this.branches[i].recordGroup();
        }

        private boolean evaluateOne(int i, boolean retryGroup) {
            NativeDensityProgram program = this.programs[i];
            Workspace branch = this.branches[i];
            boolean grouped = branch.plan.position() > 0;
            if ((!grouped || retryGroup) && NativeDensitySampler.evaluateLattice(program, branch.inputs, branch.plan,
                this.x, this.y, this.z, this.width, this.height, this.stepXz, this.stepY, this.outputs[i])) {
                this.accept(i);
                return grouped;
            }
            if (!grouped) return false;
            branch.resetPlan();
            branch.grouping = false;
            if (this.prepare(program, branch) && NativeDensitySampler.evaluateLattice(program, branch.inputs, branch.plan,
                this.x, this.y, this.z, this.width, this.height, this.stepXz, this.stepY, this.outputs[i])) this.accept(i);
            return false;
        }
    }

    static final class Workspace {
        private static final int MAX_INPUTS = NativeDensityProgramCompiler.MAX_INPUTS;
        private static final int MAX_ENTRY_BYTES = 2 + 8 * Long.BYTES;
        final IdentityHashMap<DensityFunction, Boolean> shared;
        private Workspace[] branches = new Workspace[0];
        private boolean grouping = true;
        final ByteBuffer plan = ByteBuffer.allocateDirect(MAX_INPUTS * MAX_ENTRY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        private final Object[] keepAlive = new Object[MAX_INPUTS * 2];
        private int references;
        private boolean busy;
        private boolean groupedPerlin;
        private boolean groupedBlended;
        ByteBuffer inputs;
        private double[] scratch;

        Workspace() {
            this(new IdentityHashMap<>());
        }

        private Workspace(IdentityHashMap<DensityFunction, Boolean> shared) {
            this.shared = shared;
        }

        private void reset(int inputCount, int size) {
            this.grouping = true;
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
            for (Workspace branch : this.branches) if (branch != null) branch.resetPlan();
            resetPlan();
            busy = false;
        }

        boolean sample(DensityFunction source, PerlinSectionCache sections, int slot, int count, int x, int y, int z) {
            if (this.grouping && NativeDensitySampler.canGroupNoise() && Boolean.FALSE.equals(shared.get(source))
                && group(source, slot, x, y, z)) return true;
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
