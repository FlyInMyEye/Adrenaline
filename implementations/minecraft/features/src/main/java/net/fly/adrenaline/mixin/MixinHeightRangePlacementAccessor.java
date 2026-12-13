package net.fly.adrenaline.mixin;

import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HeightRangePlacement.class)
public interface MixinHeightRangePlacementAccessor {
    @Accessor("height")
    HeightProvider adrenaline$getHeight();
}
