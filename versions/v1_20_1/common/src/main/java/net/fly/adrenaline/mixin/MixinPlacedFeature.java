package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.worldgen.PlacementPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlacedFeature.class)
public class MixinPlacedFeature {
    @Shadow @Final private Holder<ConfiguredFeature<?, ?>> feature;
    @Shadow @Final private List<PlacementModifier> placement;
    @Unique private volatile PlacementPlan adrenaline$placementPlan;

    @WrapMethod(method = "placeWithContext")
    @ControlsOptimization(Optimization.FEATURE_PLACEMENT)
    private boolean adrenaline$placeWithPlan(PlacementContext context, RandomSource random, BlockPos origin, Operation<Boolean> original) {
        if (!AdrenalineConfig.featurePlacementOptimizationsEnabled() || !PlacementPlan.available()) {
            return original.call(context, random, origin);
        }
        PlacementPlan plan = this.adrenaline$placementPlan;
        if (plan == null || !plan.matches(this.placement)) {
            plan = new PlacementPlan(this.placement);
            this.adrenaline$placementPlan = plan;
        }
        if (!plan.compiled()) return original.call(context, random, origin);
        return plan.place(context, random, origin, this.feature.value());
    }
}
