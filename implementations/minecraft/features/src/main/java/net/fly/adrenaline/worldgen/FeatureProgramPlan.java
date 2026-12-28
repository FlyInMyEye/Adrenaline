package net.fly.adrenaline.worldgen;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.fly.adrenaline.mixin.MixinMultifaceSpreaderConfigAccessor;
import net.fly.adrenaline.natives.NativeFeatureProgram;
import net.fly.adrenaline.natives.NativeFeatureSampler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.MultifaceSpreader.SpreadConfig;
import net.minecraft.world.level.block.MultifaceSpreader.SpreadPos;
import net.minecraft.world.level.block.MultifaceSpreader.SpreadType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class FeatureProgramPlan {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ThreadLocal<ArrayDeque<Workspace>> WORKERS = ThreadLocal.withInitial(ArrayDeque::new);
    private final SpreadConfig config;
    private final MultifaceBlock block;
    private final BlockState defaultState;
    private final StateDefinition<Block, BlockState> definition;
    private final SpreadType[] types;
    private final NativeFeatureProgram program;
    private final BlockPos[] offsets;
    private final FeatureProgramCompiler.Pair[] pairs;
    private final int[][] properties;
    private final int[][] supports;
    private final AtomicReferenceArray<Preparation[]> inputs = new AtomicReferenceArray<>(65);
    private final FeatureBlockTraits traits;
    private final BlockState[] variants = new BlockState[128];
    private final boolean nativeWrite;
    private final Boolean other;

    FeatureProgramPlan(SpreadConfig config, MultifaceBlock block, SpreadType[] types, NativeFeatureProgram program,
                       BlockPos[] offsets, FeatureProgramCompiler.Pair[] pairs, Boolean other) {
        this.config = config;
        this.block = block;
        this.defaultState = block.defaultBlockState();
        this.definition = block.getStateDefinition();
        this.types = types;
        this.program = program;
        this.offsets = offsets;
        this.pairs = pairs;
        this.other = other;
        this.properties = new int[pairs.length][offsets.length];
        this.supports = new int[pairs.length][offsets.length];
        for (int i = 0; i < pairs.length; i++) {
            int end = i + 1 == pairs.length ? program.instructions().size() : pairs[i + 1].start();
            for (int pc = pairs[i].start(); pc < end; pc++) {
                var instruction = program.instructions().get(pc);
                switch (instruction.operation()) {
                    case ANY, NONE, NOT_ALL -> this.properties[i][instruction.a()] |= instruction.b();
                    case COMPOSE -> this.properties[i][instruction.a()] |= FeatureBlockTraits.TARGET
                        | (63 << FeatureBlockTraits.FACE_SHIFT) | FeatureBlockTraits.WATERLOGGED
                        | ((instruction.c() & 64) != 0 ? FeatureBlockTraits.WATER_SOURCE : 0);
                    case STURDY -> this.supports[i][instruction.a()] |= 1 << instruction.b();
                    default -> {}
                }
            }
        }
        this.traits = new FeatureBlockTraits(block);
        boolean simple = true;
        for (var property : block.getStateDefinition().getProperties()) {
            if (property == BlockStateProperties.WATERLOGGED) continue;
            boolean face = false;
            for (Direction direction : DIRECTIONS) face |= property == MultifaceBlock.getFaceProperty(direction);
            simple &= face;
        }
        if (simple) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                int variant = FeatureBlockTraits.faces(state);
                if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) variant |= 64;
                this.variants[variant] = state;
            }
        }
        Method write = FeatureProgramHooks.method(config.getClass(), boolean.class, LevelAccessor.class, SpreadPos.class, BlockState.class, boolean.class);
        Method writer = FeatureProgramHooks.method(MultifaceSpreader.class, Optional.class, LevelAccessor.class, SpreadPos.class, boolean.class);
        this.nativeWrite = simple && write != null && write.getDeclaringClass() == SpreadConfig.class && FeatureProgramHooks.original(write)
            && FeatureProgramHooks.original(writer) && FeatureProgramHooks.originalCalls(FeatureProgramPlan.class, "compose");
    }

    public static boolean available(LevelAccessor level) {
        return level.getClass() == WorldGenRegion.class;
    }

    public boolean matches(SpreadConfig config) {
        return this.config == config && config instanceof MixinMultifaceSpreaderConfigAccessor access
            && access.adrenaline$featureBlock() == this.block && this.block.defaultBlockState() == this.defaultState
            && this.block.getStateDefinition() == this.definition && Arrays.equals(this.types, config.getSpreadTypes());
    }

    public long spread(MultifaceSpreader spreader, BlockState source, LevelAccessor level, BlockPos origin, boolean mark) {
        if (spreader.getClass() != MultifaceSpreader.class || source.getClass() != BlockState.class || !this.matches(this.config)) {
            return -1;
        }
        int faces = FeatureBlockTraits.faces(source);
        boolean other = this.other != null ? this.other : this.config.isOtherBlockValidAsSource(source);
        if (!other && (faces == 0 || faces == 63)) return 0;
        ArrayDeque<Workspace> workers = WORKERS.get();
        Workspace workspace = workers.pollFirst();
        if (workspace == null) workspace = new Workspace();
        ByteBuffer packet = workspace.packet;
        packet.putInt(0, faces).putInt(4, other ? 1 : 0).putInt(8, 0).putInt(40, 0).putInt(44, 0);
        this.clear(packet);
        long count = 0;
        int completedFrom = -1;
        int segment = 0;
        int segmentPair = 0;
        Preparation[] inputs = this.inputs(faces, other);
        boolean prepare = true;
        try {
            while (true) {
                if (prepare) {
                    this.prepare(workspace, level, origin, inputs[segmentPair]);
                    prepare = false;
                }
                int event = NativeFeatureSampler.execute(this.program, packet);
                if (event < 0) return count + this.remaining(spreader, source, level, origin, mark, segment, completedFrom);
                if (event == 0) return count;
                if (event == 3 && this.query(workspace, level, origin)) continue;
                if (event == 2 || event == 3) {
                    if (spreader.spreadFromFaceTowardDirection(source, level, origin, DIRECTIONS[packet.getInt(24)], DIRECTIONS[packet.getInt(28)], mark).isPresent()) count++;
                } else {
                    int point = packet.getInt(16);
                    BlockPos offset = this.offsets[point];
                    BlockPos position = origin.offset(offset);
                    Direction face = DIRECTIONS[packet.getInt(20)];
                    BlockState result = this.variants[packet.getInt(36)];
                    boolean placed;
                    if (this.nativeWrite && result != null) {
                        if (mark) level.getChunk(position).markPosForPostprocessing(position);
                        placed = level.setBlock(position, result, 2);
                    } else {
                        placed = spreader.spreadToFace(level, new SpreadPos(position, face), mark).isPresent();
                    }
                    if (placed) count++;
                }
                packet.putInt(8, packet.getInt(32)).putInt(40, 0).putInt(44, 0);
                segment = packet.getInt(8);
                while (segmentPair < this.pairs.length && this.pairs[segmentPair].start() < segment) segmentPair++;
                this.clear(packet);
                prepare = true;
                completedFrom = packet.getInt(24);
                if (!this.matches(this.config)) return count + this.remaining(spreader, source, level, origin, mark, packet.getInt(8), completedFrom);
            }
        } finally {
            workers.addFirst(workspace);
        }
    }

    private long remaining(MultifaceSpreader spreader, BlockState source, LevelAccessor level, BlockPos origin, boolean mark,
                           int pc, int completedFrom) {
        long count = 0;
        Direction current = null;
        boolean enabled = false;
        for (var pair : this.pairs) {
            if (pair.start() < pc) continue;
            if (pair.from() != current) {
                current = pair.from();
                enabled = current.ordinal() == completedFrom || ((FeatureSpreaderAccess) spreader).adrenaline$featureConfig().canSpreadFrom(source, current);
            }
            if (enabled && spreader.spreadFromFaceTowardDirection(source, level, origin, current, pair.to(), mark).isPresent()) count++;
        }
        return count;
    }

    private void clear(ByteBuffer packet) {
        for (int i = 0; i < this.offsets.length; i++) packet.putInt(48 + i * 4, 0);
    }

    private boolean query(Workspace workspace, LevelAccessor level, BlockPos origin) {
        ByteBuffer packet = workspace.packet;
        int point = packet.getInt(16);
        BlockPos offset = this.offsets[point];
        workspace.position.set(origin.getX() + offset.getX(), origin.getY() + offset.getY(), origin.getZ() + offset.getZ());
        BlockState state = level.getBlockState(workspace.position);
        int kind = packet.getInt(36);
        if (kind == 0) {
            int flags = this.traits.flags(state);
            if ((flags & FeatureBlockTraits.BASIC_KNOWN) == 0) return false;
            packet.putInt(48 + point * 4, flags);
        } else {
            Direction face = DIRECTIONS[packet.getInt(20)];
            boolean result = kind == 1 ? MultifaceBlock.canAttachTo(level, face, workspace.position, state)
                : state.isFaceSturdy(level, workspace.position, face);
            packet.putInt(36, result ? 1 : 0).putInt(44, packet.getInt(8) + 1);
        }
        return true;
    }

    private Preparation[] inputs(int faces, boolean other) {
        int mode = other ? 64 : faces;
        Preparation[] cached = this.inputs.get(mode);
        if (cached != null) return cached;
        Preparation[] result = new Preparation[this.pairs.length + 1];
        Preparation next = new Preparation(0, new int[this.offsets.length], new int[this.offsets.length]);
        result[this.pairs.length] = next;
        for (int i = this.pairs.length - 1; i >= 0; i--) {
            var pair = this.pairs[i];
            if (other || (faces & (1 << pair.from().ordinal())) != 0 && (faces & (1 << pair.to().ordinal())) == 0) {
                int points = next.points;
                int[] properties = next.properties.clone();
                int[] supports = next.supports.clone();
                for (int point = 0; point < this.offsets.length; point++) {
                    properties[point] |= this.properties[i][point];
                    supports[point] |= this.supports[i][point];
                    if (properties[point] != 0 || supports[point] != 0) points |= 1 << point;
                }
                next = new Preparation(points, properties, supports);
            }
            result[i] = next;
        }
        return this.inputs.compareAndSet(mode, null, result) ? result : this.inputs.get(mode);
    }

    private void prepare(Workspace workspace, LevelAccessor level, BlockPos origin, Preparation preparation) {
        int inputs = preparation.points;
        int known = 0;
        try {
            while (inputs != 0) {
                int point = Integer.numberOfTrailingZeros(inputs);
                inputs &= inputs - 1;
                BlockPos offset = this.offsets[point];
                workspace.position.set(origin.getX() + offset.getX(), origin.getY() + offset.getY(), origin.getZ() + offset.getZ());
                if (level.hasChunk(workspace.position.getX() >> 4, workspace.position.getZ() >> 4)) {
                    try {
                        BlockState state = level.getBlockState(workspace.position);
                        int index = 0;
                        while (index < known && workspace.states[index] != state) index++;
                        int flags;
                        if (index < known) {
                            flags = workspace.flags[index];
                        } else {
                            flags = preparation.properties[point] == 0 ? 0 : this.traits.flags(state, preparation.properties[point]);
                            if (this.traits.reusable() && (flags & FeatureBlockTraits.BASIC_KNOWN) != 0) {
                                workspace.states[known] = state;
                                workspace.flags[known] = flags;
                                workspace.points[known] = 0;
                                known++;
                            }
                        }
                        if (index < known) workspace.points[index] |= 1 << point;
                        if (preparation.supports[point] != 0) flags |= PreparedFeatureSupport.flags(state, level, workspace.position, preparation.supports[point]);
                        workspace.packet.putInt(48 + point * 4, flags);
                    } catch (RuntimeException ignored) {
                    }
                }
            }
            for (int i = 0; i < known; i++) {
                if (this.traits.valid(workspace.states[i], workspace.flags[i])) continue;
                int points = workspace.points[i];
                while (points != 0) {
                    int point = Integer.numberOfTrailingZeros(points);
                    points &= points - 1;
                    workspace.packet.putInt(48 + point * 4, 0);
                }
            }
        } finally {
            Arrays.fill(workspace.states, 0, known, null);
        }
    }

    private static BlockState compose(BlockState state, Direction direction) {
        return state.setValue(MultifaceBlock.getFaceProperty(direction), true);
    }

    private record Preparation(int points, int[] properties, int[] supports) {}

    private static final class Workspace {
        private final ByteBuffer packet = ByteBuffer.allocateDirect(NativeFeatureProgram.PACKET_BYTES).order(ByteOrder.nativeOrder());
        private final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        private final BlockState[] states = new BlockState[NativeFeatureProgram.MAX_POINTS];
        private final int[] flags = new int[NativeFeatureProgram.MAX_POINTS];
        private final int[] points = new int[NativeFeatureProgram.MAX_POINTS];
    }
}
