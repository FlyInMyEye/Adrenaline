package net.fly.adrenaline.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RepeatingPlacement.class)
public interface MixinRepeatingPlacementInvoker {
    @Invoker("count")
    int adrenaline$count(RandomSource random, BlockPos position);
}
