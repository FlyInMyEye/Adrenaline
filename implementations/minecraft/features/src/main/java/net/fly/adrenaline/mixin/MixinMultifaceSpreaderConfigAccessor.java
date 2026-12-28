package net.fly.adrenaline.mixin;

import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultifaceSpreader.DefaultSpreaderConfig.class)
public interface MixinMultifaceSpreaderConfigAccessor {
    @Accessor("block")
    MultifaceBlock adrenaline$featureBlock();
}
