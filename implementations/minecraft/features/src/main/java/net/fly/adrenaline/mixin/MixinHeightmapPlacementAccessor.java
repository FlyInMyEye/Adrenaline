package net.fly.adrenaline.mixin;

import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HeightmapPlacement.class)
public interface MixinHeightmapPlacementAccessor {
    @Accessor("heightmap")
    Heightmap.Types adrenaline$getHeightmap();
}
