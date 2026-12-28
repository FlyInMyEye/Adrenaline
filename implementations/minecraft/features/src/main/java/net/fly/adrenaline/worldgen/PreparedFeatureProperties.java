package net.fly.adrenaline.worldgen;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import net.fly.adrenaline.mixin.MixinHolderReferenceAccessor;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

public final class PreparedFeatureProperties {
    private static final int KNOWN = 1 << 31;
    private static final int DYNAMIC = 1;
    private static final int SOURCE = 1 << 25;
    private static final int WATER_BLOCK = 1 << 26;
    private static final GuardedFieldReads.Policy BASE_READS = baseReads();
    private static final GuardedFieldReads.Policy FLUID_READS = FeatureProgramHooks.watchedCalls(PreparedFeatureProperties.class, "fluidProperties", FluidState.class);
    private static final boolean FIXED_BASE = BASE_READS != null && BASE_READS.immutable();
    private static final boolean SHARED_TAGS = FeatureProgramHooks.originalCalls(PreparedFeatureProperties.class, "tag")
        && FeatureProgramHooks.original(FeatureProgramHooks.method(Holder.Reference.class, void.class, Collection.class))
        && FeatureProgramHooks.original(FeatureProgramHooks.method(Holder.Reference.class, boolean.class, TagKey.class))
        && FeatureProgramHooks.original(FeatureProgramHooks.method(Block.class, Holder.Reference.class));
    private static final Set<Fluid> FIXED_FLUIDS = fixedFluids();

    private PreparedFeatureProperties() {}

    public static boolean available() {
        return FIXED_BASE;
    }

    public static void prepare() {
        if (!FIXED_BASE) return;
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (state.getClass() != BlockState.class) continue;
            try {
                base(state);
                if (SHARED_TAGS) tags(state, state.getBlock());
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        for (FluidState state : Fluid.FLUID_STATE_REGISTRY) {
            try {
                if (FIXED_FLUIDS.contains(state.getType())) fluid(state);
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
    }

    public static int flags(BlockState state, MultifaceBlock target) {
        return flags(state, target, -1);
    }

    public static int flags(BlockState state, MultifaceBlock target, int required) {
        int flags = base(state);
        if (flags == 0) return 0;
        Block block = state.getBlock();
        int fluid = (required & (FeatureBlockTraits.FLUID_ALLOWED | FeatureBlockTraits.WATER_SOURCE)) != 0
            || (required & FeatureBlockTraits.WATER) != 0 && (flags & WATER_BLOCK) != 0 ? fluid(state.getFluidState()) : 0;
        if ((flags & WATER_BLOCK) != 0 && (fluid & SOURCE) != 0) flags |= FeatureBlockTraits.WATER;
        if (state.is(target)) flags |= FeatureBlockTraits.TARGET;
        else flags &= ~(63 << FeatureBlockTraits.FACE_SHIFT);
        return flags & ~WATER_BLOCK | fluid & ~SOURCE | ((required & FeatureBlockTraits.FIRE) != 0 ? tags(state, block) : 0);
    }

    private static int base(BlockState state) {
        if (!FIXED_BASE || !(state instanceof FeatureStateLookup lookup)) return 0;
        int flags = lookup.adrenaline$featureFlags();
        if (flags == 0) {
            flags = baseProperties(state);
            if (!BASE_READS.fields().isEmpty() && BASE_READS.snapshot(state) == null) return 0;
            lookup.adrenaline$featureFlags(flags);
        }
        return flags;
    }

    private static int baseProperties(BlockState state) {
        int flags = KNOWN | FeatureBlockTraits.faces(state) << FeatureBlockTraits.FACE_SHIFT;
        if (state.isAir()) flags |= FeatureBlockTraits.AIR;
        if (state.canBeReplaced()) flags |= FeatureBlockTraits.REPLACEABLE;
        if (state.is(Blocks.WATER)) flags |= WATER_BLOCK;
        if (state.is(Blocks.SCULK) || state.is(Blocks.SCULK_CATALYST) || state.is(Blocks.MOVING_PISTON)) flags |= FeatureBlockTraits.FORBIDDEN;
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) flags |= FeatureBlockTraits.WATERLOGGED;
        return flags;
    }

    private static int fluid(FluidState state) {
        if (!((Object) state instanceof FeatureStateLookup lookup)) return fluidProperties(state);
        int flags = lookup.adrenaline$featureFlags();
        if (flags == 0) {
            if (FIXED_FLUIDS.contains(state.getType()) && (FLUID_READS.fields().isEmpty() || FLUID_READS.snapshot(state) != null)) {
                flags = KNOWN | fluidProperties(state);
            } else {
                flags = DYNAMIC;
            }
            lookup.adrenaline$featureFlags(flags);
        }
        return flags == DYNAMIC ? fluidProperties(state) : flags & ~KNOWN;
    }

    private static int fluidProperties(FluidState state) {
        int flags = 0;
        boolean water = state.is(Fluids.WATER);
        if (state.isSource()) flags |= SOURCE;
        if (state.isEmpty() || water) flags |= FeatureBlockTraits.FLUID_ALLOWED;
        if (water && (flags & SOURCE) != 0) flags |= FeatureBlockTraits.WATER_SOURCE;
        return flags;
    }

    private static int tags(BlockState state, Block block) {
        if (!SHARED_TAGS || !(block instanceof FeatureBlockLookup lookup)) return tag(state);
        Holder.Reference<Block> holder = block.builtInRegistryHolder();
        if (holder.getClass() != Holder.Reference.class) return tag(state);
        Object tags = ((MixinHolderReferenceAccessor<?>) holder).adrenaline$getTags();
        TagFlags cached = lookup.adrenaline$featureTags();
        if (cached == null || cached.tags != tags) {
            int flags = tag(state);
            if (tags != ((MixinHolderReferenceAccessor<?>) holder).adrenaline$getTags()) return flags;
            cached = new TagFlags(tags, flags);
            lookup.adrenaline$featureTags(cached);
        }
        return cached.flags;
    }

    private static int tag(BlockState state) {
        return state.is(BlockTags.FIRE) ? FeatureBlockTraits.FIRE : 0;
    }

    private static GuardedFieldReads.Policy baseReads() {
        var base = FeatureProgramHooks.watchedCalls(PreparedFeatureProperties.class, "baseProperties", BlockState.class);
        var faces = FeatureProgramHooks.watchedCalls(FeatureBlockTraits.class, "faces", BlockState.class);
        if (base == null || faces == null) return null;
        var fields = new ArrayList<>(base.fields());
        fields.addAll(faces.fields());
        return new GuardedFieldReads.Policy(fields);
    }

    private static Set<Fluid> fixedFluids() {
        if (FLUID_READS == null || !FLUID_READS.immutable()) return Set.of();
        var result = new ArrayList<Fluid>();
        for (Fluid fluid : List.of(Fluids.EMPTY, Fluids.WATER, Fluids.FLOWING_WATER, Fluids.LAVA, Fluids.FLOWING_LAVA)) {
            Method source = FeatureProgramHooks.method(fluid.getClass(), boolean.class, FluidState.class);
            Method same = FeatureProgramHooks.method(fluid.getClass(), boolean.class, Fluid.class);
            if (FeatureProgramHooks.original(source) && FeatureProgramHooks.original(same) && empty(fluid)) result.add(fluid);
        }
        return Set.copyOf(result);
    }

    private static boolean empty(Fluid fluid) {
        try {
            var calls = FeatureProgramHooks.calls(PreparedFeatureProperties.class, "isEmpty");
            if (calls == null || calls.size() != 1) return false;
            calls = FeatureProgramHooks.calls(FluidState.class, calls.get(0).name);
            if (calls == null) return false;
            for (var call : calls) {
                if (call.owner.equals(Fluid.class.getName().replace('.', '/')) && call.desc.equals("()Z")) {
                    return FeatureProgramHooks.original(FeatureProgramHooks.named(fluid.getClass(), call.name));
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
        }
        return false;
    }

    private static boolean isEmpty(FluidState state) { return state.isEmpty(); }

    public record TagFlags(Object tags, int flags) {}
}
