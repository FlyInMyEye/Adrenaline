package net.fly.adrenaline.mixin;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = {
    "net.minecraft.util.CubicSpline$Multipoint",
    "net.minecraft.world.level.levelgen.NoiseChunk$NoiseInterpolator",
    "net.minecraft.world.level.levelgen.NoiseChunk$FlatCache",
    "net.minecraft.world.level.levelgen.DensityFunctions$Spline",
    "net.minecraft.world.level.levelgen.DensityFunctions$Spline$Coordinate",
    "net.minecraft.world.level.levelgen.DensityFunctions$Noise",
    "net.minecraft.world.level.levelgen.SurfaceRules$Context",
    "net.minecraft.world.level.levelgen.RandomState$1",
    "net.minecraft.world.level.levelgen.feature.GeodeFeature",
    "net.minecraft.world.level.levelgen.feature.OreFeature",
    "net.minecraft.world.level.levelgen.feature.TreeFeature",
    "net.minecraft.world.level.levelgen.placement.PlacedFeature",
    "net.minecraft.world.level.levelgen.placement.RepeatingPlacement",
    "net.minecraft.world.level.levelgen.placement.PlacementFilter",
    "net.minecraft.world.level.levelgen.placement.InSquarePlacement",
    "net.minecraft.world.level.levelgen.placement.HeightRangePlacement",
    "net.minecraft.world.level.levelgen.placement.HeightmapPlacement",
    "net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement",
    "net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest",
    "net.minecraft.world.level.levelgen.structure.templatesystem.BlockStateMatchTest",
    "net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest",
    "net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest",
    "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase",
    "net.minecraft.core.Holder$Reference",
    "net.minecraft.world.level.chunk.PalettedContainer$Data"
}, priority = 1)
public class MixinAdditionalOptimizationTakeoverDetector {
}
