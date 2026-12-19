package net.fly.adrenaline.mixin;

import net.fly.adrenaline.compat.ControlsOptimization;
import net.fly.adrenaline.compat.OptimizationTakeoverRegistry.Optimization;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import java.util.List;
import java.util.function.Function;

import net.fly.adrenaline.config.AdrenalineConfig;
import net.fly.adrenaline.mixin.levelgen.AdrenalineMixinCacheAllInCellAccessor;
import net.fly.adrenaline.mixin.levelgen.AdrenalineMixinNoiseInterpolatorView;
import net.fly.adrenaline.worldgen.DensityMapCache;
import net.fly.adrenaline.worldgen.AdrenalineShiftedNoiseAccess;
import net.fly.adrenaline.worldgen.CellDensityCompiler;
import net.fly.adrenaline.worldgen.CellDensityEvaluator;
import net.fly.adrenaline.worldgen.NativeCellDensityEvaluator;
import net.fly.adrenaline.worldgen.NativeSliceLattice;
import net.fly.adrenaline.worldgen.NativeDensityProgram;
import net.fly.adrenaline.worldgen.NativeDensityProgramCompiler;
import net.fly.adrenaline.natives.NativeDensitySampler;
import net.fly.adrenaline.worldgen.AdrenalineSectionNoiseAccess;
import net.fly.adrenaline.worldgen.NoiseInterpolationKernel;
import net.fly.adrenaline.worldgen.AdrenalineNoiseChunkCoordinateAccess;
import net.fly.adrenaline.worldgen.AdrenalineCellGridAccess;
import net.fly.adrenaline.worldgen.AdrenalineNoiseChunkMaterialAccess;
import net.fly.adrenaline.worldgen.PerlinBatching;
import net.fly.adrenaline.worldgen.PerlinSectionCache;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseChunk.class)
public abstract class MixinNoiseChunk implements AdrenalineNoiseChunkCoordinateAccess, AdrenalineCellGridAccess, AdrenalineSectionNoiseAccess {

    @Shadow protected abstract DensityFunction wrap(DensityFunction function);

    @Shadow private int cellCountXZ;
    @Shadow private int cellCountY;
    @Shadow private List<?> interpolators;
    @Shadow private List<?> cellCaches;
    @Shadow private int cellNoiseMinY;
    @Shadow private int firstCellZ;
    @Shadow private int firstCellX;
    @Shadow private int cellHeight;
    @Shadow private int cellWidth;
    @Shadow private int cellStartBlockY;
    @Shadow private int cellStartBlockZ;
    @Shadow private int cellStartBlockX;
    @Shadow private int inCellY;
    @Shadow private int inCellX;
    @Shadow private int inCellZ;
    @Shadow private long arrayInterpolationCounter;
    @Shadow private long interpolationCounter;
    @Shadow private boolean fillingCell;
    @Shadow private DensityFunction.ContextProvider sliceFillingContextProvider;
    @Shadow private Long2IntMap preliminarySurfaceLevel;
    @Shadow private DensityFunction initialDensityNoJaggedness;
    @Unique private NativeDensityProgram adrenaline$surfaceProgram;
    @Unique private boolean adrenaline$surfaceProgramInitialized;
    @Shadow private NoiseSettings noiseSettings;

    @Unique private DensityMapCache adrenaline$densityMapCache;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
    @ControlsOptimization(value = Optimization.DENSITY_MAPPING, local = true)
    private DensityFunction.Visitor adrenaline$cacheRouterMapping(DensityFunction.Visitor visitor) {
        return this.adrenaline$mappingVisitor(visitor);
    }

    @ModifyArg(method = {"<init>", "cachedClimateSampler"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    @ControlsOptimization(value = Optimization.DENSITY_MAPPING, local = true)
    private DensityFunction.Visitor adrenaline$cacheDensityMapping(DensityFunction.Visitor visitor) {
        return this.adrenaline$mappingVisitor(visitor);
    }

    @Unique
    private DensityFunction.Visitor adrenaline$mappingVisitor(DensityFunction.Visitor visitor) {
        if (!AdrenalineConfig.densityMappingOptimizationsEnabled()) {
            return visitor;
        }
        if (this.adrenaline$densityMapCache == null) {
            this.adrenaline$densityMapCache = new DensityMapCache(visitor);
        }
        return this.adrenaline$densityMapCache;
    }

    @Inject(method = "cachedClimateSampler", at = @At("RETURN"), cancellable = true)
    @ControlsOptimization(value = Optimization.BIOME_CLIMATE, local = true)
    private void adrenaline$cacheClimateColumns(NoiseRouter router, List<Climate.ParameterPoint> spawnTarget, CallbackInfoReturnable<Climate.Sampler> cir) {
        this.adrenaline$densityMapCache = null;
        if (!AdrenalineConfig.biomeClimateOptimizationsEnabled()) {
            return;
        }
        Climate.Sampler sampler = cir.getReturnValue();
        DensityFunction temperature = this.adrenaline$cacheClimateNoise(sampler.temperature());
        DensityFunction humidity = this.adrenaline$cacheClimateNoise(sampler.humidity());
        if (temperature != sampler.temperature() || humidity != sampler.humidity()) {
            cir.setReturnValue(new Climate.Sampler(temperature, humidity, sampler.continentalness(), sampler.erosion(),
                sampler.depth(), sampler.weirdness(), sampler.spawnTarget()));
        }
    }

    @Unique
    private DensityFunction adrenaline$cacheClimateNoise(DensityFunction function) {
        if (function instanceof AdrenalineShiftedNoiseAccess shifted && shifted.adrenaline$isHeightIndependent()) {
            return this.wrap(DensityFunctions.flatCache(function));
        }
        return function;
    }

    @Unique
    private AdrenalineMixinNoiseInterpolatorView[] adrenaline$interpolatorArray;

    @Unique
    private AdrenalineMixinCacheAllInCellAccessor[] adrenaline$cellCacheArray;

    @Unique
    private CellDensityEvaluator[] adrenaline$cellDensityEvaluators;

    @Unique
    private CellDensityEvaluator[] adrenaline$sliceDensityEvaluators;

    @Unique private double[] adrenaline$noise000;
    @Unique private double[] adrenaline$noise001;
    @Unique private double[] adrenaline$noise100;
    @Unique private double[] adrenaline$noise101;
    @Unique private double[] adrenaline$noise010;
    @Unique private double[] adrenaline$noise011;
    @Unique private double[] adrenaline$noise110;
    @Unique private double[] adrenaline$noise111;
    @Unique private double[] adrenaline$valueXZ00;
    @Unique private double[] adrenaline$valueXZ01;
    @Unique private double[] adrenaline$valueXZ10;
    @Unique private double[] adrenaline$valueXZ11;
    @Unique private double[] adrenaline$valueZ0;
    @Unique private double[] adrenaline$valueZ1;
    @Unique private double[] adrenaline$values;
    @Unique private PerlinSectionCache adrenaline$perlinSections;
    @Unique private NativeSliceLattice adrenaline$sliceLattices;
    @Unique private int adrenaline$perlinSectionBaseCellX = Integer.MIN_VALUE;
    @Unique
    private final Function<DensityFunction, DensityFunction> adrenaline$wrapNewFunction = this::adrenaline$wrapNew;

    @Unique
    private final AdrenalineMutableSinglePointContext adrenaline$singlePointContext = new AdrenalineMutableSinglePointContext();

    @Unique
    private AdrenalineMixinNoiseInterpolatorView[] adrenaline$interpolatorArray() {
        AdrenalineMixinNoiseInterpolatorView[] cached = this.adrenaline$interpolatorArray;
        int size = this.interpolators.size();
        if (cached == null || cached.length != size) {
            cached = new AdrenalineMixinNoiseInterpolatorView[size];
            for (int i = 0; i < size; i++) {
                cached[i] = (AdrenalineMixinNoiseInterpolatorView) this.interpolators.get(i);
            }
            this.adrenaline$interpolatorArray = cached;
            this.adrenaline$initializeInterpolationArrays(size);
        }
        return cached;
    }

    @Unique
    private void adrenaline$initializeInterpolationArrays(int size) {
        this.adrenaline$noise000 = new double[size];
        this.adrenaline$noise001 = new double[size];
        this.adrenaline$noise100 = new double[size];
        this.adrenaline$noise101 = new double[size];
        this.adrenaline$noise010 = new double[size];
        this.adrenaline$noise011 = new double[size];
        this.adrenaline$noise110 = new double[size];
        this.adrenaline$noise111 = new double[size];
        this.adrenaline$valueXZ00 = new double[size];
        this.adrenaline$valueXZ01 = new double[size];
        this.adrenaline$valueXZ10 = new double[size];
        this.adrenaline$valueXZ11 = new double[size];
        this.adrenaline$valueZ0 = new double[size];
        this.adrenaline$valueZ1 = new double[size];
        this.adrenaline$values = new double[size];
        this.adrenaline$sliceDensityEvaluators = null;
        this.adrenaline$perlinSections = null;
        this.adrenaline$sliceLattices = null;
        this.adrenaline$perlinSectionBaseCellX = Integer.MIN_VALUE;
    }

    @Unique
    private AdrenalineMixinCacheAllInCellAccessor[] adrenaline$cellCacheArray() {
        AdrenalineMixinCacheAllInCellAccessor[] cached = this.adrenaline$cellCacheArray;
        int size = this.cellCaches.size();
        if (cached == null || cached.length != size) {
            cached = new AdrenalineMixinCacheAllInCellAccessor[size];
            for (int i = 0; i < size; i++) {
                cached[i] = (AdrenalineMixinCacheAllInCellAccessor) this.cellCaches.get(i);
            }
            this.adrenaline$cellCacheArray = cached;
        }
        return cached;
    }

    @Unique
    private CellDensityEvaluator[] adrenaline$cellDensityEvaluators(AdrenalineMixinCacheAllInCellAccessor[] cellCaches) {
        CellDensityEvaluator[] cached = this.adrenaline$cellDensityEvaluators;
        if (cached == null || cached.length != cellCaches.length) {
            cached = new CellDensityEvaluator[cellCaches.length];
            for (int i = 0; i < cellCaches.length; i++) {
                cached[i] = CellDensityCompiler.compile(cellCaches[i].adrenaline$getNoiseFiller());
            }
            this.adrenaline$cellDensityEvaluators = cached;
        }
        return cached;
    }

    @Unique
    private CellDensityEvaluator[] adrenaline$sliceDensityEvaluators(AdrenalineMixinNoiseInterpolatorView[] interpolators) {
        CellDensityEvaluator[] cached = this.adrenaline$sliceDensityEvaluators;
        if (cached == null || cached.length != interpolators.length) {
            cached = new CellDensityEvaluator[interpolators.length];
            for (int i = 0; i < interpolators.length; i++) {
                cached[i] = CellDensityCompiler.compileSlice(interpolators[i].adrenaline$getNoiseFiller());
            }
            this.adrenaline$sliceDensityEvaluators = cached;
        }
        return cached;
    }

    @Unique
    private void adrenaline$fillSlice(boolean useFirstSlice, int cellX) {
        this.cellStartBlockX = cellX * this.cellWidth;
        this.inCellX = 0;
        AdrenalineMixinNoiseInterpolatorView[] interpolatorArray = this.adrenaline$interpolatorArray();
        CellDensityEvaluator[] sliceEvaluators = this.adrenaline$sliceDensityEvaluators(interpolatorArray);
        boolean nativePerlin = AdrenalineConfig.nativePerlinBatchingEnabled();
        boolean nativeBlended = AdrenalineConfig.nativeBlendedNoiseEnabled();
        boolean nativeSection = nativePerlin || nativeBlended;
        if (nativeSection && this.adrenaline$perlinSectionBaseCellX == Integer.MIN_VALUE) {
            this.adrenaline$perlinSectionBaseCellX = cellX;
            this.adrenaline$perlinSections = new PerlinSectionCache(
                cellX * this.cellWidth,
                this.cellNoiseMinY * this.cellHeight,
                this.firstCellZ * this.cellWidth,
                this.cellWidth,
                this.cellHeight,
                this.cellCountXZ + 1,
                this.cellCountY + 1,
                this.cellCountXZ + 1
            );
        }
        boolean nativeLattice = nativeSection && AdrenalineConfig.nativeDensityEvaluationEnabled();
        if (nativeLattice && this.adrenaline$sliceLattices == null) {
            this.adrenaline$sliceLattices = NativeSliceLattice.evaluate(sliceEvaluators, (NoiseChunk) (Object) this,
                this.adrenaline$perlinSections, this.adrenaline$perlinSectionBaseCellX * this.cellWidth,
                this.cellNoiseMinY * this.cellHeight, this.firstCellZ * this.cellWidth,
                this.cellCountXZ + 1, this.cellCountY + 1, this.cellWidth, this.cellHeight);
        }
        double[][] lattices = nativeLattice ? this.adrenaline$sliceLattices.current(nativePerlin, nativeBlended) : null;
        int perlinXIndex = cellX - this.adrenaline$perlinSectionBaseCellX;
        for (int cellZ = 0; cellZ < this.cellCountXZ + 1; cellZ++) {
            int currentCellZ = this.firstCellZ + cellZ;
            this.cellStartBlockZ = currentCellZ * this.cellWidth;
            this.inCellZ = 0;
            this.arrayInterpolationCounter++;
            for (int i = 0; i < interpolatorArray.length; i++) {
                AdrenalineMixinNoiseInterpolatorView interpolator = interpolatorArray[i];
                double[] slice = (useFirstSlice ? interpolator.adrenaline$getSlice0() : interpolator.adrenaline$getSlice1())[cellZ];
                if (lattices != null && perlinXIndex >= 0 && perlinXIndex <= this.cellCountXZ && lattices[i] != null) {
                    double[] lattice = lattices[i];
                    System.arraycopy(lattice, (perlinXIndex * (this.cellCountXZ + 1) + cellZ) * slice.length, slice, 0, slice.length);
                    this.sliceFillingContextProvider.forIndex(slice.length - 1);
                    continue;
                }
                if (nativeSection) {
                    PerlinBatching.enterSection(this.adrenaline$perlinSections, perlinXIndex, cellZ, this.sliceFillingContextProvider);
                }
                try {
                    CellDensityEvaluator evaluator = sliceEvaluators[i];
                    if (evaluator == null) {
                        interpolator.adrenaline$fillArray(slice, this.sliceFillingContextProvider);
                    } else {
                        if (evaluator instanceof NativeCellDensityEvaluator nativeEvaluator
                            && nativeEvaluator.fillSlice(slice, this.sliceFillingContextProvider, this.cellStartBlockX,
                                this.cellNoiseMinY * this.cellHeight, this.cellStartBlockZ, this.cellHeight)) {
                            continue;
                        }
                        if (nativePerlin) {
                            PerlinBatching.begin(slice.length);
                        }
                        try {
                            evaluator.fill(slice, this.sliceFillingContextProvider);
                        } finally {
                            if (nativePerlin) {
                                PerlinBatching.end();
                            }
                        }
                    }
                } finally {
                    if (nativeSection) {
                        PerlinBatching.exitSection();
                    }
                }
            }
        }
        this.arrayInterpolationCounter++;
    }

    @Unique private boolean adrenaline$checkSectionAir;
    @Unique private boolean adrenaline$sectionAir;

    @Unique
    private void adrenaline$fillCellCaches() {
        this.arrayInterpolationCounter++;

        AdrenalineMixinCacheAllInCellAccessor[] cellCacheArray = this.adrenaline$cellCacheArray();
        CellDensityEvaluator[] evaluators = this.adrenaline$cellDensityEvaluators(cellCacheArray);
        for (int i = 0; i < cellCacheArray.length; i++) {
            AdrenalineMixinCacheAllInCellAccessor cache = cellCacheArray[i];
            CellDensityEvaluator evaluator = evaluators[i];
            if (evaluator == null) {
                cache.adrenaline$getNoiseFiller().fillArray(cache.adrenaline$getValues(), (NoiseChunk) (Object) this);
            } else if (this.adrenaline$checkSectionAir && i == cellCacheArray.length - 1
                && evaluator instanceof NativeCellDensityEvaluator compiled) {
                if (compiled.fillSection(cache.adrenaline$getValues(), (NoiseChunk) (Object) this, true)) {
                    this.adrenaline$sectionAir = true;
                    this.arrayInterpolationCounter++;
                    return;
                }
            } else {
                evaluator.fill(cache.adrenaline$getValues(), (NoiseChunk) (Object) this);
            }
        }
        ((AdrenalineNoiseChunkMaterialAccess) this).adrenaline$fillMaterialArrays((NoiseChunk) (Object) this);

        this.arrayInterpolationCounter++;
    }

    @Override
    public boolean adrenaline$supportsSectionTraversal(int minCellY, int cellCountY) {
        if (this.cellWidth != 4 || this.cellHeight != 8 || this.cellCountXZ != 4
            || this.cellNoiseMinY != minCellY || this.cellCountY != cellCountY) {
            return false;
        }
        for (CellDensityEvaluator evaluator : this.adrenaline$cellDensityEvaluators(this.adrenaline$cellCacheArray())) {
            if (!(evaluator instanceof NativeCellDensityEvaluator)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public NativeDensityProgram adrenaline$sectionDensityProgram() {
        AdrenalineMixinCacheAllInCellAccessor[] caches = this.adrenaline$cellCacheArray();
        if (caches.length == 0
            || caches[caches.length - 1].adrenaline$getValues() != ((AdrenalineNoiseChunkMaterialAccess) this).adrenaline$finalDensityValues()) {
            return null;
        }
        CellDensityEvaluator[] evaluators = this.adrenaline$cellDensityEvaluators(caches);
        for (int i = 0; i < evaluators.length - 1; i++) {
            if (!(evaluators[i] instanceof NativeCellDensityEvaluator compiled) || compiled.program().inputCount() != 0) {
                return null;
            }
        }
        return evaluators[caches.length - 1] instanceof NativeCellDensityEvaluator compiled ? compiled.program() : null;
    }

    @Override
    public boolean adrenaline$selectSectionCell(int cellY, int cellZ) {
        this.adrenaline$checkSectionAir = true;
        try {
            ((NoiseChunk) (Object) this).selectCellYZ(cellY, cellZ);
            return this.adrenaline$sectionAir;
        } finally {
            this.adrenaline$checkSectionAir = false;
            this.adrenaline$sectionAir = false;
        }
    }

    @Override
    public void adrenaline$setSectionCellX(int cellX) {
        this.cellStartBlockX = (this.firstCellX + cellX) * this.cellWidth;
    }

    @Override
    public void adrenaline$updateYCoordinate(int blockY) {
        this.inCellY = blockY - this.cellStartBlockY;
    }

    @Override
    public int adrenaline$getCellStartBlockX() {
        return this.cellStartBlockX;
    }

    @Override
    public int adrenaline$getCellStartBlockY() {
        return this.cellStartBlockY;
    }

    @Override
    public int adrenaline$getCellStartBlockZ() {
        return this.cellStartBlockZ;
    }

    @Override
    public int adrenaline$getCellWidth() {
        return this.cellWidth;
    }

    @Override
    public int adrenaline$getCellHeight() {
        return this.cellHeight;
    }

    @Override
    public void adrenaline$updateXCoordinate(int blockX) {
        this.inCellX = blockX - this.cellStartBlockX;
    }

    @Override
    public void adrenaline$advanceCellPosition(int index, int steps) {
        this.inCellX = index >> 2 & 3;
        this.inCellY = 7 - (index >> 4);
        this.inCellZ = index & 3;
        this.interpolationCounter += steps;
    }

    @Override
    public void adrenaline$updateZCoordinate(int blockZ) {
        this.inCellZ = blockZ - this.cellStartBlockZ;
        this.interpolationCounter++;
    }

    @ControlsOptimization(Optimization.DENSITY_WRAPPERS)
    @ModifyArg(method = "wrap", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), index = 1, require = 0)
    private Function<DensityFunction, DensityFunction> adrenaline$reuseWrapperFunction(Function<DensityFunction, DensityFunction> original) {
        return AdrenalineConfig.densityWrapperOptimizationsEnabled() ? this.adrenaline$wrapNewFunction : original;
    }

    @Unique
    private DensityFunction adrenaline$wrapNew(DensityFunction densityFunction) {
        return ((MixinNoiseChunkWrapNewInvoker) this).adrenaline$invokeWrapNew(densityFunction);
    }

    @Unique
    private void adrenaline$forEachInterpolator(InterpolatorAction action) {
        AdrenalineMixinNoiseInterpolatorView[] interpolatorArray = this.adrenaline$interpolatorArray();
        for (int i = 0; i < interpolatorArray.length; i++) {
            action.accept(interpolatorArray[i]);
        }
    }

    @Inject(method = "fillSlice", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization(Optimization.NOISE_SLICES)
    private void adrenaline$fillSlice(boolean useFirstSlice, int cellX, CallbackInfo ci) {
        if (!AdrenalineConfig.noiseSliceOptimizationsEnabled()) {
            return;
        }

        this.adrenaline$fillSlice(useFirstSlice, cellX);
        ci.cancel();
    }

    @Inject(method = "selectCellYZ", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization({Optimization.CELL_CACHE, Optimization.INTERPOLATION})
    private void adrenaline$selectCellYZ(int cellY, int cellZ, CallbackInfo ci) {
        if (!AdrenalineConfig.cellCacheOptimizationsEnabled() && !AdrenalineConfig.noiseChunkOptimizationsEnabled()) {
            return;
        }

        AdrenalineMixinNoiseInterpolatorView[] interpolators = this.adrenaline$interpolatorArray();
        for (int index = 0; index < interpolators.length; index++) {
            AdrenalineMixinNoiseInterpolatorView interpolator = interpolators[index];
            interpolator.adrenaline$selectCellYZ(cellY, cellZ);
            double[][] slice0 = interpolator.adrenaline$getSlice0();
            double[][] slice1 = interpolator.adrenaline$getSlice1();
            this.adrenaline$noise000[index] = slice0[cellZ][cellY];
            this.adrenaline$noise001[index] = slice0[cellZ + 1][cellY];
            this.adrenaline$noise100[index] = slice1[cellZ][cellY];
            this.adrenaline$noise101[index] = slice1[cellZ + 1][cellY];
            this.adrenaline$noise010[index] = slice0[cellZ][cellY + 1];
            this.adrenaline$noise011[index] = slice0[cellZ + 1][cellY + 1];
            this.adrenaline$noise110[index] = slice1[cellZ][cellY + 1];
            this.adrenaline$noise111[index] = slice1[cellZ + 1][cellY + 1];
        }
        this.fillingCell = true;
        this.cellStartBlockY = (cellY + this.cellNoiseMinY) * this.cellHeight;
        this.cellStartBlockZ = (this.firstCellZ + cellZ) * this.cellWidth;
        if (AdrenalineConfig.cellCacheOptimizationsEnabled()) {
            this.adrenaline$fillCellCaches();
        } else {
            this.arrayInterpolationCounter++;
            for (Object entry : this.cellCaches) {
                AdrenalineMixinCacheAllInCellAccessor cache = (AdrenalineMixinCacheAllInCellAccessor) entry;
                cache.adrenaline$getNoiseFiller().fillArray(cache.adrenaline$getValues(), (NoiseChunk) (Object) this);
            }
            this.arrayInterpolationCounter++;
        }
        this.fillingCell = false;
        ci.cancel();
    }

    @Inject(method = "updateForY", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization(Optimization.INTERPOLATION)
    private void adrenaline$updateForY(int blockY, double yLerp, CallbackInfo ci) {
        if (!AdrenalineConfig.noiseChunkOptimizationsEnabled()) {
            return;
        }

        this.inCellY = blockY - this.cellStartBlockY;
        this.adrenaline$interpolatorArray();
        NoiseInterpolationKernel.interpolateY(yLerp, this.adrenaline$noise000, this.adrenaline$noise001, this.adrenaline$noise100, this.adrenaline$noise101, this.adrenaline$noise010, this.adrenaline$noise011, this.adrenaline$noise110, this.adrenaline$noise111, this.adrenaline$valueXZ00, this.adrenaline$valueXZ01, this.adrenaline$valueXZ10, this.adrenaline$valueXZ11);
        ci.cancel();
    }

    @Inject(method = "updateForX", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization(Optimization.INTERPOLATION)
    private void adrenaline$updateForX(int blockX, double xLerp, CallbackInfo ci) {
        if (!AdrenalineConfig.noiseChunkOptimizationsEnabled()) {
            return;
        }

        this.inCellX = blockX - this.cellStartBlockX;
        this.adrenaline$interpolatorArray();
        NoiseInterpolationKernel.interpolateX(xLerp, this.adrenaline$valueXZ00, this.adrenaline$valueXZ01, this.adrenaline$valueXZ10, this.adrenaline$valueXZ11, this.adrenaline$valueZ0, this.adrenaline$valueZ1);
        ci.cancel();
    }

    @Inject(method = "updateForZ", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization(Optimization.INTERPOLATION)
    private void adrenaline$updateForZ(int blockZ, double zLerp, CallbackInfo ci) {
        if (!AdrenalineConfig.noiseChunkOptimizationsEnabled()) {
            return;
        }

        this.inCellZ = blockZ - this.cellStartBlockZ;
        this.interpolationCounter++;
        AdrenalineMixinNoiseInterpolatorView[] interpolators = this.adrenaline$interpolatorArray();
        NoiseInterpolationKernel.interpolateZ(zLerp, this.adrenaline$valueZ0, this.adrenaline$valueZ1, this.adrenaline$values);
        for (int index = 0; index < interpolators.length; index++) {
            interpolators[index].adrenaline$setValue(this.adrenaline$values[index]);
        }
        ci.cancel();
    }

    @Inject(method = "swapSlices", at = @At("HEAD"), cancellable = true)
    @ControlsOptimization(Optimization.INTERPOLATION)
    private void adrenaline$swapSlices(CallbackInfo ci) {
        if (!AdrenalineConfig.noiseChunkOptimizationsEnabled()) {
            return;
        }

        this.adrenaline$forEachInterpolator(AdrenalineMixinNoiseInterpolatorView::adrenaline$swapSlices);
        ci.cancel();
    }

    @WrapMethod(method = "preliminarySurfaceLevel")
    @ControlsOptimization(Optimization.PRELIMINARY_SURFACE)
    private int adrenaline$preliminarySurfaceLevel(int blockX, int blockZ, Operation<Integer> original) {
        if (!AdrenalineConfig.preliminarySurfaceOptimizationsEnabled()) {
            return original.call(blockX, blockZ);
        }
        int x = QuartPos.toBlock(QuartPos.fromBlock(blockX));
        int z = QuartPos.toBlock(QuartPos.fromBlock(blockZ));
        long key = ColumnPos.asLong(x, z);
        int cached = this.preliminarySurfaceLevel.get(key);
        if (cached != 0 || this.preliminarySurfaceLevel.containsKey(key)) {
            return cached;
        }

        int minY = this.noiseSettings.minY();
        int maxY = minY + this.noiseSettings.height();
        AdrenalineMutableSinglePointContext context = this.adrenaline$singlePointContext;
        context.adrenaline$setX(x);
        context.adrenaline$setZ(z);
        if (AdrenalineConfig.nativeDensityEvaluationEnabled()) {
            if (!this.adrenaline$surfaceProgramInitialized) {
                this.adrenaline$surfaceProgramInitialized = true;
                this.adrenaline$surfaceProgram = NativeDensityProgramCompiler.compileColumn(this.initialDensityNoJaggedness).program();
            }
            NativeDensityProgram program = this.adrenaline$surfaceProgram;
            context.adrenaline$setY(maxY);
            if (program != null && program.prepareColumn(context)) {
                int height = NativeDensitySampler.preliminarySurfaceLevel(program, x, z, minY, maxY, this.cellHeight);
                if (height != Integer.MIN_VALUE) {
                    this.preliminarySurfaceLevel.put(key, height);
                    return height;
                }
            }
        }
        for (int y = maxY; y >= minY; y -= this.cellHeight) {
            context.adrenaline$setY(y);
            if (this.initialDensityNoJaggedness.compute(context) > 0.390625D) {
                this.preliminarySurfaceLevel.put(key, y);
                return y;
            }
        }
        this.preliminarySurfaceLevel.put(key, Integer.MAX_VALUE);
        return Integer.MAX_VALUE;
    }

    @FunctionalInterface
    private interface InterpolatorAction {
        void accept(AdrenalineMixinNoiseInterpolatorView interpolator);
    }

    @Unique
    private static final class AdrenalineMutableSinglePointContext implements DensityFunction.FunctionContext {

        private int x;
        private int y;
        private int z;

        private void adrenaline$setX(int x) {
            this.x = x;
        }

        private void adrenaline$setY(int y) {
            this.y = y;
        }

        private void adrenaline$setZ(int z) {
            this.z = z;
        }

        @Override
        public int blockX() {
            return this.x;
        }

        @Override
        public int blockY() {
            return this.y;
        }

        @Override
        public int blockZ() {
            return this.z;
        }
    }
}
