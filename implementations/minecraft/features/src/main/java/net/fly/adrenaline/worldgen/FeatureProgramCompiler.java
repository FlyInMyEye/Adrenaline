package net.fly.adrenaline.worldgen;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.fly.adrenaline.mixin.MixinMultifaceSpreaderConfigAccessor;
import net.fly.adrenaline.natives.NativeFeatureProgram;
import net.fly.adrenaline.natives.NativeFeatureProgram.Builder;
import net.fly.adrenaline.natives.NativeFeatureProgram.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.MultifaceSpreader.SpreadConfig;
import net.minecraft.world.level.block.MultifaceSpreader.SpreadType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class FeatureProgramCompiler {
    private FeatureProgramCompiler() {}

    public static FeatureProgramPlan compile(SpreadConfig config) {
        try {
            return lower(config);
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    private static FeatureProgramPlan lower(SpreadConfig config) {
        if (!(config instanceof MixinMultifaceSpreaderConfigAccessor access) || !FeatureBlockTraits.available()
            || !FeatureSpreadLoops.STABLE_CONFIG || !FeatureSpreadLoops.ALL_DIRECTIONS || !FeatureSpreadLoops.FACE_DIRECTIONS || !FeatureSpreadLoops.SINGLE_DIRECTION) return null;
        MultifaceBlock block = access.adrenaline$featureBlock();
        Method selector = FeatureProgramHooks.method(MultifaceSpreader.class, Optional.class, BlockState.class,
            BlockGetter.class, BlockPos.class, Direction.class, Direction.class, MultifaceSpreader.SpreadPredicate.class);
        Method directions = FeatureProgramHooks.method(Direction.class, Stream.class);
        Method typesMethod = FeatureProgramHooks.method(config.getClass(), SpreadType[].class);
        if (!FeatureProgramHooks.original(selector) || !FeatureProgramHooks.original(directions) || typesMethod == null) return null;
        if (!FeatureProgramHooks.original(typesMethod) || !NativeFeatureRegistry.source(typesMethod.getDeclaringClass())) {
            var uniform = FeatureProgramHooks.uniform(typesMethod);
            if (uniform == null || uniform.snapshot(config) == null) return null;
        }
        Method replace = FeatureProgramHooks.method(MultifaceSpreader.DefaultSpreaderConfig.class, boolean.class,
            BlockGetter.class, BlockPos.class, BlockPos.class, Direction.class, BlockState.class);
        try {
            if (replace == null) return null;
            replace = FeatureProgramHooks.named(config.getClass(), replace.getName(), replace.getParameterTypes());
            var replacement = NativeFeatureRegistry.replacement(replace.getDeclaringClass());
            Bindings bindings = configuration(config, block);
            if (replacement == null || !FeatureProgramHooks.original(replace) || bindings == null || !block(block)) return null;
            SpreadType[] types = config.getSpreadTypes().clone();
            if (types.length == 0 || types.length > 16) return null;
            var builder = new Builder();
            List<BlockPos> points = new ArrayList<>();
            List<Pair> pairs = new ArrayList<>();
            point(points, BlockPos.ZERO);
            int defaultMask = FeatureBlockTraits.faces(block.defaultBlockState());
            boolean water = block.defaultBlockState().hasProperty(BlockStateProperties.WATERLOGGED);
            boolean defaultWater = water && block.defaultBlockState().getValue(BlockStateProperties.WATERLOGGED);
            for (Direction from : Direction.values()) {
                for (Direction to : Direction.values()) {
                    if (from.getAxis() == to.getAxis()) continue;
                    int start = builder.emit(Operation.PAIR, from.ordinal(), to.ordinal(), 0);
                    for (SpreadType type : types) {
                        if (type == null) return null;
                        Method geometry = FeatureProgramHooks.method(type.getClass(), MultifaceSpreader.SpreadPos.class,
                            BlockPos.class, Direction.class, Direction.class);
                        if (!FeatureProgramHooks.original(geometry)) return null;
                        var spread = type.getSpreadPos(BlockPos.ZERO, to, from);
                        Direction face = spread.face();
                        if (!block.defaultBlockState().hasProperty(MultifaceBlock.getFaceProperty(face))) return null;
                        int target = point(points, spread.pos());
                        int support = point(points, spread.pos().relative(face));
                        boolean wrap = spread.pos().distManhattan(BlockPos.ZERO) == 2;
                        int obstacle = point(points, BlockPos.ZERO.relative(face.getOpposite()));
                        Candidate candidate = new Candidate(target, support, obstacle, face.ordinal(), wrap);
                        replacement.emit(builder, candidate);
                        candidate.fail(builder.emit(Operation.NOT_ALL, target, FeatureBlockTraits.TARGET | (1 << (FeatureBlockTraits.FACE_SHIFT + face.ordinal())), 0));
                        candidate.fail(builder.emit(Operation.SUPPORT, support, face.ordinal(), 0));
                        builder.emit(Operation.COMPOSE, target, face.ordinal(), defaultMask | (water ? 64 : 0) | (defaultWater ? 128 : 0));
                        builder.emit(Operation.WRITE, target, face.ordinal(), 0);
                        for (int failure : candidate.failures) builder.target(failure, builder.position());
                    }
                    builder.target(start, builder.position());
                    pairs.add(new Pair(start, from, to));
                }
            }
            if (points.size() > NativeFeatureProgram.MAX_POINTS) return null;
            return new FeatureProgramPlan(config, block, types, builder.build(points.size()), points.toArray(BlockPos[]::new), pairs.toArray(Pair[]::new), bindings.other);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            return null;
        }
    }

    private static int point(List<BlockPos> points, BlockPos point) {
        int index = points.indexOf(point);
        if (index >= 0) return index;
        points.add(point.immutable());
        return points.size() - 1;
    }

    private static Bindings configuration(SpreadConfig config, MultifaceBlock block) throws ReflectiveOperationException {
        Boolean other = null;
        for (String helper : List.of("from", "face", "other", "select", "state")) {
            var calls = FeatureProgramHooks.calls(FeatureProgramCompiler.class, helper);
            if (calls == null || calls.size() != 1) return null;
            var call = calls.get(0);
            Method base = switch (helper) {
                case "from", "face" -> FeatureProgramHooks.named(config.getClass(), call.name, BlockState.class, Direction.class);
                case "other" -> FeatureProgramHooks.named(config.getClass(), call.name, BlockState.class);
                case "select" -> FeatureProgramHooks.named(config.getClass(), call.name, BlockGetter.class, BlockPos.class, MultifaceSpreader.SpreadPos.class);
                default -> FeatureProgramHooks.named(config.getClass(), call.name, BlockState.class, BlockGetter.class, BlockPos.class, Direction.class);
            };
            Class<?> expected = helper.equals("select") || helper.equals("state") ? MultifaceSpreader.DefaultSpreaderConfig.class : SpreadConfig.class;
            if (helper.equals("other")) {
                if (!FeatureProgramHooks.original(base) || !NativeFeatureRegistry.source(base.getDeclaringClass())) {
                    var uniform = FeatureProgramHooks.uniform(base);
                    if (uniform == null || uniform.snapshot(config) == null) return null;
                    other = config.isOtherBlockValidAsSource(block.defaultBlockState());
                }
            } else if (!FeatureProgramHooks.original(base) || base.getDeclaringClass() != expected) return null;
        }
        return new Bindings(other);
    }

    private static boolean block(MultifaceBlock block) {
        Method placement = FeatureProgramHooks.method(block.getClass(), BlockState.class, BlockState.class, BlockGetter.class, BlockPos.class, Direction.class);
        Method valid = FeatureProgramHooks.method(block.getClass(), boolean.class, BlockGetter.class, BlockState.class, BlockPos.class, Direction.class);
        Method supported = FeatureProgramHooks.method(block.getClass(), boolean.class, Direction.class);
        return placement != null && valid != null && supported != null
            && placement.getDeclaringClass() == MultifaceBlock.class && valid.getDeclaringClass() == MultifaceBlock.class
            && supported.getDeclaringClass() == MultifaceBlock.class && FeatureProgramHooks.original(placement)
            && FeatureProgramHooks.original(valid) && FeatureProgramHooks.original(supported);
    }

    private static boolean from(SpreadConfig config, BlockState state, Direction direction) { return config.canSpreadFrom(state, direction); }
    private static boolean face(SpreadConfig config, BlockState state, Direction direction) { return config.hasFace(state, direction); }
    private static boolean other(SpreadConfig config, BlockState state) { return config.isOtherBlockValidAsSource(state); }
    private static boolean select(SpreadConfig config, BlockGetter level, BlockPos origin, MultifaceSpreader.SpreadPos candidate) { return config.canSpreadInto(level, origin, candidate); }
    private static BlockState state(SpreadConfig config, BlockState state, BlockGetter level, BlockPos position, Direction face) { return config.getStateForPlacement(state, level, position, face); }

    public record Pair(int start, Direction from, Direction to) {}
    private record Bindings(Boolean other) {}

    public static final class Candidate {
        private final int point, support, obstacle, face;
        private final boolean wrap;
        private final List<Integer> failures = new ArrayList<>();

        private Candidate(int point, int support, int obstacle, int face, boolean wrap) {
            this.point = point;
            this.support = support;
            this.obstacle = obstacle;
            this.face = face;
            this.wrap = wrap;
        }

        public int point() { return this.point; }
        public int support() { return this.support; }
        public int obstacle() { return this.obstacle; }
        public int face() { return this.face; }
        public boolean wrap() { return this.wrap; }
        public void fail(int instruction) { this.failures.add(instruction); }
    }
}
