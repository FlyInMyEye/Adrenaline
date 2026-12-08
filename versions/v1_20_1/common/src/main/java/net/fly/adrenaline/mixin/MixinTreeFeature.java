package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.worldgen.SetIteratorCache;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeFeature.class)
public class MixinTreeFeature {
    @Inject(method = "updateLeaves", at = @At("HEAD"), require = 0)
    @ControlsOptimization(Optimization.LEAF_DISTANCE)
    private static void adrenaline$prepareLeafIterator(LevelAccessor level, BoundingBox bounds, Set<BlockPos> trunks,
                                                       Set<BlockPos> roots, Set<BlockPos> decorations, CallbackInfoReturnable<DiscreteVoxelShape> cir,
                                                       @Share("leafIterator") LocalRef<SetIteratorCache<BlockPos>> shared) {
        if (AdrenalineConfig.leafDistanceOptimizationsEnabled()) shared.set(new SetIteratorCache<>());
    }

    @WrapOperation(method = "updateLeaves", at = @At(value = "INVOKE", target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"), require = 0)
    private static Iterator<BlockPos> adrenaline$reuseLeafIterator(Set<BlockPos> positions, Operation<Iterator<BlockPos>> original,
                                                                  @Share("leafIterator") LocalRef<SetIteratorCache<BlockPos>> shared) {
        SetIteratorCache<BlockPos> cache = shared.get();
        if (cache == null || positions.getClass() != HashSet.class) return original.call(positions);
        Iterator<BlockPos> iterator = cache.get(positions);
        return iterator != null ? iterator : cache.remember(positions, original.call(positions));
    }

    @WrapOperation(method = "updateLeaves", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"), require = 0)
    private static boolean adrenaline$invalidateLeafIterator(Set<BlockPos> positions, Object position, Operation<Boolean> original,
                                                             @Share("leafIterator") LocalRef<SetIteratorCache<BlockPos>> shared) {
        boolean added = original.call(positions, position);
        SetIteratorCache<BlockPos> cache = shared.get();
        if (added && cache != null) cache.invalidate(positions);
        return added;
    }
}
