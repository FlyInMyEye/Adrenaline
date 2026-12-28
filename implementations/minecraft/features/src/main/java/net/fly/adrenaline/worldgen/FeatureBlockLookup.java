package net.fly.adrenaline.worldgen;

import net.fly.adrenaline.worldgen.PreparedFeatureProperties.TagFlags;

public interface FeatureBlockLookup {
    TagFlags adrenaline$featureTags();
    void adrenaline$featureTags(TagFlags tags);
}
