package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fly.adrenaline.worldgen.DecorationRegion;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
public abstract class MixinDecorationRegion implements DecorationRegion.Access {
    @Unique private DecorationRegion adrenaline$decoration;

    @Override
    public DecorationRegion adrenaline$decoration() {
        return this.adrenaline$decoration;
    }

    @Override
    public void adrenaline$decoration(DecorationRegion region) {
        this.adrenaline$decoration = region;
    }

    @Inject(method = "getChunk(II)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), cancellable = true, require = 0)
    private void adrenaline$decorationChunk(int x, int z, CallbackInfoReturnable<ChunkAccess> cir) {
        DecorationRegion region = this.adrenaline$decoration;
        if (region == null) return;
        ChunkAccess chunk = region.get(x, z);
        if (chunk != null) cir.setReturnValue(chunk);
    }

    @ModifyReturnValue(method = "getChunk(II)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("RETURN"), require = 0)
    private ChunkAccess adrenaline$rememberChunk(ChunkAccess chunk, int x, int z) {
        DecorationRegion region = this.adrenaline$decoration;
        if (region != null) region.remember(x, z, chunk);
        return chunk;
    }
}
