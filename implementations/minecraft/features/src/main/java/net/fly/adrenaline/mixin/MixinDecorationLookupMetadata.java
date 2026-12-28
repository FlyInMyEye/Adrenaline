package net.fly.adrenaline.mixin;

import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = LevelReader.class, priority = 1)
public interface MixinDecorationLookupMetadata {}
