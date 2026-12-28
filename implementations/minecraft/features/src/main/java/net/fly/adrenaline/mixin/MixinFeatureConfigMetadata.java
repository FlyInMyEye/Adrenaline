package net.fly.adrenaline.mixin;

import net.minecraft.world.level.block.MultifaceSpreader;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = MultifaceSpreader.SpreadConfig.class, priority = 1)
public interface MixinFeatureConfigMetadata {}
