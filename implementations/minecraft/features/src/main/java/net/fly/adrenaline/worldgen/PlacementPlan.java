package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fly.adrenaline.mixin.MixinHeightRangePlacementAccessor;
import net.fly.adrenaline.mixin.MixinHeightmapPlacementAccessor;
import net.fly.adrenaline.mixin.MixinPlacementFilterInvoker;
import net.fly.adrenaline.mixin.MixinRandomOffsetPlacementAccessor;
import net.fly.adrenaline.mixin.MixinRepeatingPlacementInvoker;
import net.fly.adrenaline.worldgen.PlacementProgramCompiler.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;

public final class PlacementPlan {
    private static final boolean AVAILABLE = originalPlacement();
    private static final ThreadLocal<ArrayDeque<Invocation>> WORKERS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ClassValue<Operation> KINDS = new ClassValue<>() {
        @Override
        protected Operation computeValue(Class<?> type) {
            try {
                var method = positionsMethod(type);
                Class<?> owner = method.getDeclaringClass();
                if (SurfaceRuleHooks.hooked(owner, method.getName() + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString())) {
                    return Operation.STREAM;
                }
                if (owner == RepeatingPlacement.class) return Operation.REPEAT;
                if (owner == PlacementFilter.class) return Operation.FILTER;
                if (owner == InSquarePlacement.class) return Operation.SQUARE;
                if (owner == HeightRangePlacement.class) return Operation.HEIGHT_RANGE;
                if (owner == HeightmapPlacement.class) return Operation.HEIGHTMAP;
                if (owner == RandomOffsetPlacement.class) return Operation.OFFSET;
            } catch (ReflectiveOperationException | RuntimeException exception) {
                return Operation.STREAM;
            }
            return Operation.STREAM;
        }
    };

    private static final Map<List<Operation>, WeakReference<Program>> PROGRAMS = new WeakHashMap<>();
    private final List<PlacementModifier> source;
    private final PlacementModifier[] modifiers;
    private final Program program;

    public PlacementPlan(List<PlacementModifier> modifiers) {
        this.source = modifiers;
        this.modifiers = modifiers.toArray(PlacementModifier[]::new);
        List<Operation> operations = Arrays.stream(this.modifiers).map(modifier -> KINDS.get(modifier.getClass())).toList();
        this.program = program(operations);
    }

    private static synchronized Program program(List<Operation> operations) {
        WeakReference<Program> reference = PROGRAMS.get(operations);
        Program program = reference == null ? null : reference.get();
        if (program != null) return program;
        try {
            Executor executor = PlacementProgramCompiler.compile(MethodHandles.lookup(), Executor.class, Invocation.class, BlockPos.class, operations);
            program = new Program(operations, executor);
            PROGRAMS.remove(operations);
            PROGRAMS.put(operations, new WeakReference<>(program));
            return program;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return null;
        }
    }

    public boolean compiled() {
        return this.program != null;
    }

    public static boolean available() {
        return AVAILABLE;
    }

    public boolean matches(List<PlacementModifier> modifiers) {
        if (this.source != modifiers || this.modifiers.length != modifiers.size()) return false;
        for (int i = 0; i < this.modifiers.length; i++) {
            if (this.modifiers[i] != modifiers.get(i)) return false;
        }
        return true;
    }

    public boolean place(PlacementContext context, RandomSource random, BlockPos origin, ConfiguredFeature<?, ?> feature) {
        ArrayDeque<Invocation> workers = WORKERS.get();
        Invocation invocation = workers.pollFirst();
        if (invocation == null) invocation = new Invocation();
        invocation.bind(this, context, random, feature);
        try {
            this.program.executor.apply(invocation, origin);
            return invocation.placed;
        } finally {
            invocation.clear();
            workers.addFirst(invocation);
        }
    }

    private static Method positionsMethod(Class<?> type) throws NoSuchMethodException {
        for (var method : PlacementModifier.class.getDeclaredMethods()) {
            if (method.getReturnType() == Stream.class
                && Arrays.equals(method.getParameterTypes(), new Class<?>[]{PlacementContext.class, RandomSource.class, BlockPos.class})) {
                return type.getMethod(method.getName(), method.getParameterTypes());
            }
        }
        throw new NoSuchMethodException(type.getName());
    }

    private static boolean originalPlacement() {
        for (var method : PlacedFeature.class.getDeclaredMethods()) {
            if (method.getReturnType() == boolean.class && !method.getName().contains("$")
                && Arrays.equals(method.getParameterTypes(), new Class<?>[]{PlacementContext.class, RandomSource.class, BlockPos.class})) {
                return !SurfaceRuleHooks.hooked(PlacedFeature.class,
                    method.getName() + MethodType.methodType(boolean.class, method.getParameterTypes()).descriptorString());
            }
        }
        return false;
    }

    private record Program(List<Operation> operations, Executor executor) {
    }

    private interface Executor {
        void apply(Invocation invocation, BlockPos position);
        void resume(Invocation invocation, int index, BlockPos position);
    }

    private static int count(Invocation invocation, BlockPos position, int index) {
        return ((MixinRepeatingPlacementInvoker) invocation.plan.modifiers[index]).adrenaline$count(invocation.random, position);
    }

    private static boolean allow(Invocation invocation, BlockPos position, int index) {
        if (invocation.plan.modifiers[index].getClass() == BiomeFilter.class) {
            Boolean decision = DecorationRegion.biomeDecision(invocation.context, position);
            if (decision != null) return decision;
        }
        return ((MixinPlacementFilterInvoker) invocation.plan.modifiers[index]).adrenaline$shouldPlace(invocation.context, invocation.random, position);
    }

    private static BlockPos square(Invocation invocation, BlockPos position, int index) {
        int x = invocation.random.nextInt(16) + position.getX();
        int z = invocation.random.nextInt(16) + position.getZ();
        return new BlockPos(x, position.getY(), z);
    }

    private static BlockPos heightRange(Invocation invocation, BlockPos position, int index) {
        var modifier = (MixinHeightRangePlacementAccessor) invocation.plan.modifiers[index];
        return position.atY(modifier.adrenaline$getHeight().sample(invocation.random, invocation.context));
    }

    private static BlockPos heightmap(Invocation invocation, BlockPos position, int index) {
        var modifier = (MixinHeightmapPlacementAccessor) invocation.plan.modifiers[index];
        int x = position.getX();
        int z = position.getZ();
        int y = invocation.context.getHeight(modifier.adrenaline$getHeightmap(), x, z);
        return y > invocation.context.getMinBuildHeight() ? new BlockPos(x, y, z) : null;
    }

    private static BlockPos offset(Invocation invocation, BlockPos position, int index) {
        var modifier = (MixinRandomOffsetPlacementAccessor) invocation.plan.modifiers[index];
        int x = position.getX() + modifier.adrenaline$getXzSpread().sample(invocation.random);
        int y = position.getY() + modifier.adrenaline$getYSpread().sample(invocation.random);
        int z = position.getZ() + modifier.adrenaline$getXzSpread().sample(invocation.random);
        return new BlockPos(x, y, z);
    }

    private static void stream(Invocation invocation, BlockPos position, int index) {
        PlacementModifier modifier = invocation.plan.modifiers[index];
        try (Stream<BlockPos> positions = modifier.getPositions(invocation.context, invocation.random, position)) {
            if (positions != null) positions.sequential().forEach(invocation.consumers[index + 1]);
        }
    }

    private static void finish(Invocation invocation, BlockPos position) {
        invocation.placed |= invocation.feature.place(invocation.context.getLevel(), invocation.context.generator(), invocation.random, position);
    }

    private static final class Invocation {
        private PlacementPlan plan;
        private PlacementContext context;
        private RandomSource random;
        private ConfiguredFeature<?, ?> feature;
        private boolean placed;
        private Consumer<BlockPos>[] consumers;

        @SuppressWarnings("unchecked")
        private void bind(PlacementPlan plan, PlacementContext context, RandomSource random, ConfiguredFeature<?, ?> feature) {
            this.plan = plan;
            this.context = context;
            this.random = random;
            this.feature = feature;
            this.placed = false;
            int size = plan.modifiers.length + 1;
            int previous = this.consumers == null ? 0 : this.consumers.length;
            if (previous < size) {
                this.consumers = previous == 0 ? new Consumer[size] : Arrays.copyOf(this.consumers, size);
                for (int i = previous; i < size; i++) {
                    int next = i;
                    this.consumers[i] = position -> this.plan.program.executor.resume(this, next, position);
                }
            }
        }

        private void clear() {
            this.plan = null;
            this.context = null;
            this.random = null;
            this.feature = null;
        }
    }
}
