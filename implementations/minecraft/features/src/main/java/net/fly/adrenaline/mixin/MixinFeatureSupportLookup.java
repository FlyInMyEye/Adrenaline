package net.fly.adrenaline.mixin;

import net.fly.adrenaline.worldgen.FeatureBlockTraits;
import net.fly.adrenaline.worldgen.FeatureSupportLookup;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SupportType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
public abstract class MixinFeatureSupportLookup implements FeatureSupportLookup {
    @Unique private static final Direction[] adrenaline$directions = Direction.values();
    @Shadow public abstract boolean isFaceSturdy(Direction direction, SupportType support);

    @Override
    public int adrenaline$sturdyMask(int faces) {
        int flags = FeatureBlockTraits.STURDY_KNOWN;
        while (faces != 0) {
            int face = Integer.numberOfTrailingZeros(faces);
            faces &= faces - 1;
            Direction direction = adrenaline$directions[face];
            if (this.isFaceSturdy(direction, SupportType.FULL)) flags |= 1 << (direction.ordinal() + 6);
        }
        return flags;
    }
}
