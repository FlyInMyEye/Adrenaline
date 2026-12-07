package net.fly.adrenaline.mixin;

import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.placement.RandomOffsetPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RandomOffsetPlacement.class)
public interface MixinRandomOffsetPlacementAccessor {
    @Accessor("xzSpread")
    IntProvider adrenaline$getXzSpread();

    @Accessor("ySpread")
    IntProvider adrenaline$getYSpread();
}
