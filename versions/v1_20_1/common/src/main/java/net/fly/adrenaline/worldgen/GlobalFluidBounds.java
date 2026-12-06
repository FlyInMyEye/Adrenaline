package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.Arrays;
import net.fly.adrenaline.compat.CapturedLambdaReturns;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;

public final class GlobalFluidBounds {

    private static final boolean ORIGINAL_STATUS = originalStatus();

    private GlobalFluidBounds() {
    }

    public static int lavaCeiling(Aquifer.FluidPicker picker) {
        if (!ORIGINAL_STATUS) return Integer.MAX_VALUE;
        var statuses = CapturedLambdaReturns.values(picker, Aquifer.FluidPicker.class, Aquifer.FluidStatus.class);
        if (statuses.isEmpty()) return Integer.MAX_VALUE;
        int ceiling = Integer.MIN_VALUE;
        for (Aquifer.FluidStatus status : statuses) {
            if (status.getClass() != Aquifer.FluidStatus.class || !((Object) status instanceof AdrenalineFluidStatusAccess access)) {
                return Integer.MAX_VALUE;
            }
            if (access.adrenaline$fluidType().is(Blocks.LAVA)) ceiling = Math.max(ceiling, access.adrenaline$fluidLevel());
        }
        return ceiling;
    }

    private static boolean originalStatus() {
        boolean found = false;
        for (var method : Aquifer.FluidStatus.class.getDeclaredMethods()) {
            if (method.getReturnType() == BlockState.class && Arrays.equals(method.getParameterTypes(), new Class<?>[] {int.class})) {
                found = true;
                if (SurfaceRuleHooks.hooked(Aquifer.FluidStatus.class, method.getName()
                    + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString())) return false;
            }
        }
        return found;
    }
}
