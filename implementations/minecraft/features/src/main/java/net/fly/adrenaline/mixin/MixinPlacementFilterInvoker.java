package net.fly.adrenaline.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlacementFilter.class)
public interface MixinPlacementFilterInvoker {
    @Invoker("shouldPlace")
    boolean adrenaline$shouldPlace(PlacementContext context, RandomSource random, BlockPos position);
}
