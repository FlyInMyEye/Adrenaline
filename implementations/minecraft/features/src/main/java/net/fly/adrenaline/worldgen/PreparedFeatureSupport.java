package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class PreparedFeatureSupport {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Binding BINDING = binding();
    private static final Field FIELD = BINDING == null ? null : BINDING.cache;
    private static final VarHandle CACHE = handle(FIELD);
    private static final VarHandle GUARD = handle(BINDING == null ? null : BINDING.guard);
    private static final boolean VOLATILE_GUARD = BINDING != null && BINDING.guard != null && Modifier.isVolatile(BINDING.guard.getModifiers());
    private static final boolean AVAILABLE = CACHE != null && (BINDING.guard == null || GUARD != null);

    private PreparedFeatureSupport() {}

    public static int flags(BlockState state, BlockGetter level, BlockPos position) {
        return flags(state, level, position, 63);
    }

    static int flags(BlockState state, BlockGetter level, BlockPos position, int faces) {
        if (!AVAILABLE || faces == 0 || (faces & ~63) != 0 || state.getClass() != BlockState.class || state.getBlock().hasDynamicShape()) return 0;
        try {
            int face = Integer.numberOfTrailingZeros(faces);
            boolean supported = sturdy(state, level, position, DIRECTIONS[face]);
            if (GUARD != null) {
                boolean value = VOLATILE_GUARD ? (boolean) GUARD.getVolatile((BlockBehaviour.BlockStateBase) state)
                    : (boolean) GUARD.get((BlockBehaviour.BlockStateBase) state);
                if (value != BINDING.expected) return 0;
            }
            Object cache = CACHE.get((BlockBehaviour.BlockStateBase) state);
            if (cache == null || cache.getClass() != FIELD.getType() || !(cache instanceof FeatureSupportLookup lookup)) return 0;
            int flags = lookup.adrenaline$sturdyMask(faces);
            return ((flags & (1 << (face + 6))) != 0) == supported ? flags : 0;
        } catch (RuntimeException | LinkageError exception) {
            return 0;
        }
    }

    private static boolean sturdy(BlockState state, BlockGetter level, BlockPos position, Direction face) {
        return state.isFaceSturdy(level, position, face);
    }

    private static Binding binding() {
        try {
            var policy = FeatureProgramHooks.watchedCalls(PreparedFeatureSupport.class, "sturdy", BlockState.class);
            if (policy == null) return null;
            for (Field field : BlockBehaviour.BlockStateBase.class.getDeclaredFields()) {
                if (field.getType().isPrimitive() || Modifier.isStatic(field.getModifiers())) continue;
                Method face = FeatureProgramHooks.method(field.getType(), boolean.class, Direction.class, SupportType.class);
                if (face == null || !FeatureProgramHooks.original(face) && !GuardedFieldReads.readOnly(field.getType(), FeatureProgramHooks.key(face))) continue;
                boolean valid = true;
                Field guard = null;
                boolean expected = false;
                for (var read : policy.fields()) {
                    if (read.field().equals(field)) continue;
                    if (!read.guarded() || read.field().getType() != boolean.class || guard != null) {
                        valid = false;
                    } else {
                        guard = read.field();
                        expected = (boolean) read.expected();
                    }
                }
                if (valid) return new Binding(field, guard, expected);
            }
        } catch (RuntimeException | LinkageError exception) {
        }
        return null;
    }

    private static VarHandle handle(Field field) {
        if (field == null) return null;
        try {
            return MethodHandles.privateLookupIn(field.getDeclaringClass(), MethodHandles.lookup())
                .findVarHandle(field.getDeclaringClass(), field.getName(), field.getType());
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    private record Binding(Field cache, Field guard, boolean expected) {}
}
