package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.ConfigRuntime;
import net.fly.adrenaline.worldgen.OreCandidates;
import net.fly.adrenaline.worldgen.OreHeightmapBounds;
import net.fly.adrenaline.worldgen.OreTargets;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration.TargetBlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OreFeature.class)
public class MixinOreFeature {

    @WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/WorldGenLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"), require = 0)
    @ControlsOptimization(value = Optimization.ORE_BOUNDS, local = true)
    private int adrenaline$checkOreBounds(WorldGenLevel level, Heightmap.Types type, int x, int z, Operation<Integer> original,
                                         @Local(ordinal = 2) int minX, @Local(ordinal = 3) int minY,
                                         @Local(ordinal = 4) int minZ, @Local(ordinal = 5) int width,
                                         @Local(ordinal = 7) LocalIntRef scanX, @Local(ordinal = 8) LocalIntRef scanZ) {
        int height = original.call(level, type, x, z);
        if (x != minX || z != minZ || minY <= height || type != Heightmap.Types.OCEAN_FLOOR_WG
            || !ConfigRuntime.nativeOreBoundsEnabled()) return height;
        int result = OreHeightmapBounds.test(level, minX, minY, minZ, width);
        if (result > 0) return minY;
        if (result == 0) {
            scanX.set(minX + width);
            scanZ.set(minZ + width);
        }
        return height;
    }

    @Inject(method = "doPlace", at = @At("HEAD"), require = 0)
    private void adrenaline$prepareTargets(WorldGenLevel level, RandomSource random, OreConfiguration config,
                                           double fromX, double toX, double fromZ, double toZ, double fromY, double toY,
                                           int minX, int minY, int minZ, int width, int height, CallbackInfoReturnable<Boolean> cir,
                                           @Share("oreTargets") LocalRef<OreTargets> targets) {
        if (ConfigRuntime.oreTargetOptimizationsEnabled()) targets.set(OreTargets.create(config));
    }

    @WrapOperation(method = "doPlace", at = @At(value = "NEW", target = "Ljava/util/BitSet;"), require = 0)
    @ControlsOptimization(value = Optimization.ORE_CANDIDATES, local = true)
    private BitSet adrenaline$deferVisitedBlocks(int bits, Operation<BitSet> original,
                                                @Local(argsOnly = true) WorldGenLevel level, @Local(argsOnly = true) OreConfiguration config) {
        return ConfigRuntime.nativeOreCandidatesEnabled() && OreCandidates.available(level, config.size, bits)
            ? new BitSet() : original.call(bits);
    }

    @Inject(method = "doPlace", at = @At(value = "NEW", target = "net/minecraft/world/level/chunk/BulkSectionAccess"), cancellable = true, require = 0)
    @ControlsOptimization(value = Optimization.ORE_CANDIDATES, local = true)
    private void adrenaline$placeCandidates(WorldGenLevel level, RandomSource random, OreConfiguration config,
                                            double fromX, double toX, double fromZ, double toZ, double fromY, double toY,
                                            int minX, int minY, int minZ, int width, int height, CallbackInfoReturnable<Boolean> cir,
                                            @Local double[] spheres, @Local BlockPos.MutableBlockPos position,
                                            @Share("oreTargets") LocalRef<OreTargets> targets) {
        if (!ConfigRuntime.nativeOreCandidatesEnabled() || !OreCandidates.available(level, config.size, (long) width * width * height)) return;
        Boolean placed = OreCandidates.place(level, random, config, spheres, minX, minY, minZ, width, height, position, targets.get());
        if (placed != null) cir.setReturnValue(placed);
    }

    @WrapOperation(method = "doPlace", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), require = 0)
    @ControlsOptimization(value = Optimization.ORE_TARGETS, local = true)
    private Iterator<TargetBlockState> adrenaline$matchingTargets(List<TargetBlockState> list, Operation<Iterator<TargetBlockState>> original,
                                                                 @Local BlockState state, @Share("oreTargets") LocalRef<OreTargets> targets) {
        OreTargets filter = targets.get();
        return filter == null || !filter.matching(list) ? original.call(list) : filter.iterator(state);
    }
}
