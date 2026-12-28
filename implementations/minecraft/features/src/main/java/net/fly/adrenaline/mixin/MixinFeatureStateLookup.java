package net.fly.adrenaline.mixin;

import net.fly.adrenaline.worldgen.FeatureStateLookup;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({BlockBehaviour.BlockStateBase.class, FluidState.class})
public class MixinFeatureStateLookup implements FeatureStateLookup {
    @Unique private volatile int adrenaline$preparedFeatureFlags;

    @Override
    public int adrenaline$featureFlags() { return this.adrenaline$preparedFeatureFlags; }

    @Override
    public void adrenaline$featureFlags(int flags) { this.adrenaline$preparedFeatureFlags = flags; }
}
