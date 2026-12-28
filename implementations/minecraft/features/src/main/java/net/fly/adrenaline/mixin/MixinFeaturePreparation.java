package net.fly.adrenaline.mixin;

import net.fly.adrenaline.config.ConfigRuntime;
import net.fly.adrenaline.worldgen.PreparedFeatureProperties;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public class MixinFeaturePreparation {
    @Inject(method = "prepareLevels", at = @At("HEAD"))
    private void adrenaline$prepareFeatureLookups(CallbackInfo ci) {
        if (ConfigRuntime.nativeFeatureProgramsEnabled()) PreparedFeatureProperties.prepare();
    }
}
