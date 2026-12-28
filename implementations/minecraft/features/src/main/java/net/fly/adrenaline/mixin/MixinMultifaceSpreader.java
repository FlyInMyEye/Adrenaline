package net.fly.adrenaline.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Objects;
import java.util.Optional;
import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import net.fly.adrenaline.config.ConfigRuntime;
import net.fly.adrenaline.worldgen.FeatureProgramCompiler;
import net.fly.adrenaline.worldgen.FeatureProgramPlan;
import net.fly.adrenaline.worldgen.FeatureSpreadLoops;
import net.fly.adrenaline.worldgen.FeatureSpreadLoops.SpreadRule;
import net.fly.adrenaline.worldgen.FeatureSpreaderAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.MultifaceSpreader;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MultifaceSpreader.class)
public abstract class MixinMultifaceSpreader implements FeatureSpreaderAccess {
    @Shadow @Final private MultifaceSpreader.SpreadConfig config;
    @Unique private volatile SpreadRule adrenaline$spreadRule;
    @Unique private volatile FeatureProgramPlan adrenaline$featureProgram;
    @Unique private volatile boolean adrenaline$featureProgramAttempted;

    @Override
    public MultifaceSpreader.SpreadConfig adrenaline$featureConfig() { return this.config; }

    @Shadow
    private long spreadFromFaceTowardAllDirections(BlockState state, LevelAccessor level, BlockPos position, Direction from, boolean mark) {
        throw new AssertionError();
    }

    @Shadow
    public abstract Optional<MultifaceSpreader.SpreadPos> spreadFromFaceTowardDirection(BlockState state, LevelAccessor level,
                                                                                     BlockPos position, Direction from, Direction to, boolean mark);

    @Shadow
    public abstract Optional<MultifaceSpreader.SpreadPos> getSpreadFromFaceTowardDirection(BlockState state, BlockGetter level,
                                                                                        BlockPos position, Direction from, Direction to,
                                                                                        MultifaceSpreader.SpreadPredicate predicate);

    @Shadow
    public abstract Optional<MultifaceSpreader.SpreadPos> spreadToFace(LevelAccessor level, MultifaceSpreader.SpreadPos position, boolean mark);

    @WrapMethod(method = "spreadAll")
    @ControlsOptimization(value = {Optimization.FEATURE_SPREAD, Optimization.NATIVE_FEATURE_PROGRAMS}, local = true)
    private long adrenaline$spreadAll(BlockState state, LevelAccessor level, BlockPos position, boolean mark, Operation<Long> original) {
        if (ConfigRuntime.nativeFeatureProgramsEnabled() && FeatureProgramPlan.available(level)
            && ((Object) this).getClass() == MultifaceSpreader.class && state.getClass() == BlockState.class) {
            FeatureProgramPlan program = this.adrenaline$featureProgram;
            if (!this.adrenaline$featureProgramAttempted || program != null && !program.matches(this.config)) {
                program = FeatureProgramCompiler.compile(this.config);
                this.adrenaline$featureProgram = program;
                this.adrenaline$featureProgramAttempted = true;
            }
            if (program != null) {
                long count = program.spread((MultifaceSpreader) (Object) this, state, level, position, mark);
                if (count >= 0) return count;
            }
        }
        if (!ConfigRuntime.featureSpreadOptimizationsEnabled() || !FeatureSpreadLoops.ALL_DIRECTIONS) return original.call(state, level, position, mark);
        long count = 0;
        var directions = Direction.stream().iterator();
        while (directions.hasNext()) {
            Direction from = directions.next();
            if (this.config.canSpreadFrom(state, from)) count += this.spreadFromFaceTowardAllDirections(state, level, position, from, mark);
        }
        return count;
    }

    @WrapMethod(method = "spreadFromFaceTowardAllDirections")
    @ControlsOptimization(value = Optimization.FEATURE_SPREAD, local = true)
    private long adrenaline$spreadFace(BlockState state, LevelAccessor level, BlockPos position, Direction from, boolean mark, Operation<Long> original) {
        if (!ConfigRuntime.featureSpreadOptimizationsEnabled() || !FeatureSpreadLoops.FACE_DIRECTIONS) return original.call(state, level, position, from, mark);
        long count = 0;
        var directions = Direction.stream().iterator();
        while (directions.hasNext()) {
            if (this.spreadFromFaceTowardDirection(state, level, position, from, directions.next(), mark).isPresent()) count++;
        }
        return count;
    }

    @WrapMethod(method = "spreadFromFaceTowardDirection")
    @ControlsOptimization(value = Optimization.FEATURE_SPREAD, local = true)
    private Optional<MultifaceSpreader.SpreadPos> adrenaline$spreadDirection(BlockState state, LevelAccessor level, BlockPos position,
                                                                           Direction from, Direction to, boolean mark,
                                                                           Operation<Optional<MultifaceSpreader.SpreadPos>> original) {
        if (!ConfigRuntime.featureSpreadOptimizationsEnabled() || !FeatureSpreadLoops.SINGLE_DIRECTION) return original.call(state, level, position, from, to, mark);
        MultifaceSpreader.SpreadConfig config = this.config;
        MultifaceSpreader.SpreadPredicate predicate;
        if (FeatureSpreadLoops.STABLE_CONFIG) {
            SpreadRule rule = this.adrenaline$spreadRule;
            if (rule == null || rule.config() != config) {
                rule = new SpreadRule(config, config::canSpreadInto);
                this.adrenaline$spreadRule = rule;
            }
            predicate = rule.predicate();
        } else {
            predicate = config::canSpreadInto;
        }
        var target = this.getSpreadFromFaceTowardDirection(state, level, position, from, to, predicate);
        return target.isPresent() ? Objects.requireNonNull(this.spreadToFace(level, target.get(), mark)) : Optional.empty();
    }
}
