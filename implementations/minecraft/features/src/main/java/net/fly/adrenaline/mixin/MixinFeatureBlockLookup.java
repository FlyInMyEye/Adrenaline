package net.fly.adrenaline.mixin;

import net.fly.adrenaline.worldgen.FeatureBlockLookup;
import net.fly.adrenaline.worldgen.PreparedFeatureProperties.TagFlags;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Block.class)
public class MixinFeatureBlockLookup implements FeatureBlockLookup {
    @Unique private volatile TagFlags adrenaline$preparedFeatureTags;

    @Override
    public TagFlags adrenaline$featureTags() { return this.adrenaline$preparedFeatureTags; }

    @Override
    public void adrenaline$featureTags(TagFlags tags) { this.adrenaline$preparedFeatureTags = tags; }
}
