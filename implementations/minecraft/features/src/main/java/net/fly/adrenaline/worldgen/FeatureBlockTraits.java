package net.fly.adrenaline.worldgen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.fly.adrenaline.mixin.MixinHolderReferenceAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

public final class FeatureBlockTraits {
    public static final int AIR = 1 << 18;
    public static final int WATER = 1 << 19;
    public static final int TARGET = 1 << 20;
    public static final int REPLACEABLE = 1 << 21;
    public static final int FLUID_ALLOWED = 1 << 22;
    public static final int FIRE = 1 << 23;
    public static final int FORBIDDEN = 1 << 24;
    public static final int WATER_SOURCE = 1 << 27;
    public static final int WATERLOGGED = 1 << 28;
    public static final int ATTACH_KNOWN = 1 << 29;
    public static final int STURDY_KNOWN = 1 << 30;
    public static final int BASIC_KNOWN = 1 << 31;
    public static final int FACE_SHIFT = 12;

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final GuardedFieldReads.Policy PROPERTY_READS = propertyReads();
    private static final GuardedFieldReads.Policy FLUID_READS = FeatureProgramHooks.watchedCalls(FeatureBlockTraits.class, "properties", FluidState.class, BlockState.class);
    private static final boolean TAGS_STABLE = FeatureProgramHooks.original(FeatureProgramHooks.method(Holder.Reference.class, void.class, Collection.class));
    private final MultifaceBlock block;
    private final ConcurrentHashMap<BlockState, Entry> states = new ConcurrentHashMap<>();

    public FeatureBlockTraits(MultifaceBlock block) {
        this.block = block;
    }

    public static boolean available() {
        return PROPERTY_READS != null && FLUID_READS != null;
    }

    public int flags(BlockState state) {
        if (state.getClass() != BlockState.class || PROPERTY_READS == null || FLUID_READS == null) return 0;
        try {
            if (PreparedFeatureProperties.available() && state instanceof FeatureStateLookup) return PreparedFeatureProperties.flags(state, this.block);
            Object tags = ((MixinHolderReferenceAccessor<?>) state.getBlock().builtInRegistryHolder()).adrenaline$getTags();
            Entry entry = this.states.get(state);
            if (entry != null && TAGS_STABLE && entry.tags == tags && entry.properties.valid() && entry.fluid.valid()) return entry.flags;
            FluidState fluid = fluid(state);
            int flags = properties(state, this.block, fluid);
            var properties = PROPERTY_READS.snapshot(state);
            var fluidSnapshot = FLUID_READS.snapshot(fluid);
            if (properties == null || fluidSnapshot == null) return 0;
            if (TAGS_STABLE) this.states.put(state, new Entry(tags, flags, properties, fluidSnapshot));
            return flags;
        } catch (RuntimeException | LinkageError exception) {
            return 0;
        }
    }

    public int flags(BlockState state, BlockGetter level, BlockPos position) {
        int flags = this.flags(state);
        return (flags & BASIC_KNOWN) == 0 ? flags : flags | PreparedFeatureSupport.flags(state, level, position);
    }

    public int flags(BlockState state, int required) {
        if (state.getClass() != BlockState.class || !PreparedFeatureProperties.available() || !(state instanceof FeatureStateLookup)) {
            return this.flags(state);
        }
        try {
            return PreparedFeatureProperties.flags(state, this.block, required);
        } catch (RuntimeException | LinkageError exception) {
            return 0;
        }
    }

    public boolean reusable() {
        return TAGS_STABLE && !PreparedFeatureProperties.available();
    }

    public boolean valid(BlockState state, int flags) {
        try {
            Entry entry = this.states.get(state);
            return entry != null && entry.flags == flags
                && entry.tags == ((MixinHolderReferenceAccessor<?>) state.getBlock().builtInRegistryHolder()).adrenaline$getTags()
                && entry.properties.valid() && entry.fluid.valid();
        } catch (RuntimeException | LinkageError exception) {
            return false;
        }
    }

    public static int faces(BlockState state) {
        int mask = 0;
        for (Direction direction : DIRECTIONS) if (MultifaceBlock.hasFace(state, direction)) mask |= 1 << direction.ordinal();
        return mask;
    }

    private static FluidState fluid(BlockState state) {
        return state.getFluidState();
    }

    private static int properties(BlockState state, MultifaceBlock block, FluidState fluid) {
        int flags = BASIC_KNOWN;
        if (state.isAir()) flags |= AIR;
        if (state.is(Blocks.WATER) && fluid.isSource()) flags |= WATER;
        if (state.is(block)) flags |= TARGET | faces(state) << FACE_SHIFT;
        if (state.canBeReplaced()) flags |= REPLACEABLE;
        if (fluid.isEmpty() || fluid.is(Fluids.WATER)) flags |= FLUID_ALLOWED;
        if (fluid.isSource() && fluid.is(Fluids.WATER)) flags |= WATER_SOURCE;
        if (state.is(BlockTags.FIRE)) flags |= FIRE;
        if (state.is(Blocks.SCULK) || state.is(Blocks.SCULK_CATALYST) || state.is(Blocks.MOVING_PISTON)) flags |= FORBIDDEN;
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) flags |= WATERLOGGED;
        return flags;
    }

    private static GuardedFieldReads.Policy propertyReads() {
        var fields = new ArrayList<GuardedFieldReads.Access>();
        for (String helper : List.of("properties", "faces", "fluid")) {
            var policy = FeatureProgramHooks.watchedCalls(FeatureBlockTraits.class, helper, BlockState.class, FluidState.class);
            if (policy == null) return null;
            fields.addAll(policy.fields());
        }
        return new GuardedFieldReads.Policy(List.copyOf(fields));
    }

    private record Entry(Object tags, int flags, GuardedFieldReads.Snapshot properties, GuardedFieldReads.Snapshot fluid) {}
}
