package net.fly.adrenaline.mixin;

import net.fly.adrenaline.worldgen.AdrenalinePaletteRevision;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
public abstract class MixinPalettedContainerRevision implements AdrenalinePaletteRevision {
    @Unique private int adrenaline$readers;
    @Unique private long adrenaline$revision;
    @Unique private int adrenaline$lastIndex = -1;
    @Unique private Object adrenaline$lastValue;

    @Override
    public void adrenaline$beginReads() {
        this.adrenaline$readers++;
    }

    @Override
    public void adrenaline$endReads() {
        if (--this.adrenaline$readers == 0) {
            this.adrenaline$lastIndex = -1;
            this.adrenaline$lastValue = null;
        }
    }

    @Override
    public long adrenaline$revision() {
        return this.adrenaline$revision;
    }

    @Override
    public void adrenaline$invalidateReads() {
        if (this.adrenaline$readers == 0) return;
        this.adrenaline$revision++;
        this.adrenaline$lastIndex = -1;
        this.adrenaline$lastValue = null;
    }

    @Override
    public int adrenaline$lastIndex() {
        return this.adrenaline$lastIndex;
    }

    @Override
    public Object adrenaline$lastValue() {
        return this.adrenaline$lastValue;
    }

    @Inject(method = "getAndSet(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("RETURN"))
    private void adrenaline$changed(int index, Object value, CallbackInfoReturnable<Object> cir) {
        if (this.adrenaline$readers == 0) return;
        this.adrenaline$revision++;
        this.adrenaline$lastIndex = index;
        this.adrenaline$lastValue = value;
    }

    @Inject(method = "set(ILjava/lang/Object;)V", at = @At("RETURN"))
    private void adrenaline$set(int index, Object value, CallbackInfo ci) {
        if (this.adrenaline$readers == 0) return;
        this.adrenaline$revision++;
        this.adrenaline$lastIndex = index;
        this.adrenaline$lastValue = value;
    }

    @Inject(method = "onResize", at = @At("HEAD"))
    private void adrenaline$resize(CallbackInfoReturnable<Integer> cir) {
        if (this.adrenaline$readers == 0) return;
        this.adrenaline$revision++;
        this.adrenaline$lastIndex = -1;
        this.adrenaline$lastValue = null;
    }

    @Inject(method = "read", at = @At("HEAD"))
    private void adrenaline$read(CallbackInfo ci) {
        if (this.adrenaline$readers == 0) return;
        this.adrenaline$revision++;
        this.adrenaline$lastIndex = -1;
        this.adrenaline$lastValue = null;
    }
}
