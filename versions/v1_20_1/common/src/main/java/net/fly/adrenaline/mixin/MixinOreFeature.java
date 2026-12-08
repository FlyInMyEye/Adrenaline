package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.Iterator;
import java.util.List;
import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.worldgen.OreTargets;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration.TargetBlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OreFeature.class)
public class MixinOreFeature {

    @Inject(method = "doPlace", at = @At("HEAD"), require = 0)
    private void adrenaline$prepareTargets(WorldGenLevel level, RandomSource random, OreConfiguration config,
                                           double fromX, double toX, double fromZ, double toZ, double fromY, double toY,
                                           int minX, int minY, int minZ, int width, int height, CallbackInfoReturnable<Boolean> cir,
                                           @Share("oreTargets") LocalRef<OreTargets> targets) {
        if (AdrenalineConfig.oreTargetOptimizationsEnabled()) targets.set(OreTargets.create(config));
    }

    @WrapOperation(method = "doPlace", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), require = 0)
    @ControlsOptimization(value = Optimization.ORE_TARGETS, local = true)
    private Iterator<TargetBlockState> adrenaline$matchingTargets(List<TargetBlockState> list, Operation<Iterator<TargetBlockState>> original,
                                                                 @Local BlockState state, @Share("oreTargets") LocalRef<OreTargets> targets) {
        OreTargets filter = targets.get();
        return filter == null || !filter.matching(list) ? original.call(list) : filter.iterator(state);
    }
}
