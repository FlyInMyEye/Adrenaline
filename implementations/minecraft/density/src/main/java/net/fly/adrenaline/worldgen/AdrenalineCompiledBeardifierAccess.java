package net.fly.adrenaline.worldgen;

import net.fly.adrenaline.natives.NativeBeardifier;
import net.minecraft.world.level.levelgen.DensityFunction;

public interface AdrenalineCompiledBeardifierAccess {

    double adrenaline$computeDirect(DensityFunction.FunctionContext context);

    NativeBeardifier adrenaline$nativeBeardifier();

    long adrenaline$firstClearY();
}
