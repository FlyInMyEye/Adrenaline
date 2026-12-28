package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.fly.adrenaline.config.ConfigRuntime;
import net.fly.adrenaline.worldgen.DecorationRegion;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkGenerator.class)
public abstract class MixinBiomeDecoration {
    @WrapMethod(method = "applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V", require = 0)
    private void adrenaline$decorate(WorldGenLevel level, ChunkAccess center, StructureManager structures, Operation<Void> original) {
        if (level.getClass() != WorldGenRegion.class || !(level instanceof DecorationRegion.Access access)
            || !ConfigRuntime.featurePlacementOptimizationsEnabled() || !DecorationRegion.available()) {
            original.call(level, center, structures);
            return;
        }
        DecorationRegion previous = access.adrenaline$decoration();
        access.adrenaline$decoration(new DecorationRegion((ChunkGenerator) (Object) this, center));
        try {
            original.call(level, center, structures);
        } finally {
            access.adrenaline$decoration(previous);
        }
    }
}
