package net.fly.adrenaline.mixin;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = {Block.class, MultifaceBlock.class, MultifaceSpreader.class, MultifaceSpreader.DefaultSpreaderConfig.class, BlockBehaviour.class,
    BlockBehaviour.BlockStateBase.class, BlockState.class, StateHolder.class, FluidState.class, Direction.class,
    WorldGenRegion.class, ChunkAccess.class, LevelChunkSection.class, Holder.Reference.class,
    Fluid.class, FlowingFluid.class, EmptyFluid.class, WaterFluid.class, WaterFluid.Source.class, WaterFluid.Flowing.class,
    LavaFluid.class, LavaFluid.Source.class, LavaFluid.Flowing.class},
    targets = {"net.minecraft.world.level.block.SculkVeinBlock$SculkVeinSpreaderConfig",
        "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache"}, priority = 1)
public class MixinFeatureProgramMetadata {}
