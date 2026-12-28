package net.fly.adrenaline.worldgen;

import java.util.Arrays;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.objectweb.asm.Type;

public final class DecorationRegion implements Predicate<Holder<Biome>> {
    public interface Access {
        DecorationRegion adrenaline$decoration();
        void adrenaline$decoration(DecorationRegion region);
    }

    private static final boolean CHUNKS = original(WorldGenRegion.class, ChunkAccess.class, int.class, int.class)
        && originalChunkLookups();
    private static final boolean BIOMES = CHUNKS
        && originalBiomeFilter()
        && original(WorldGenRegion.class, BiomeManager.class)
        && original(BiomeManager.class, Holder.class, BlockPos.class)
        && original(WorldGenRegion.class, Holder.class, int.class, int.class, int.class)
        && original(ProtoChunk.class, Holder.class, int.class, int.class, int.class)
        && original(ChunkAccess.class, Holder.class, int.class, int.class, int.class)
        && original(LevelChunkSection.class, Holder.class, int.class, int.class, int.class)
        && original(LevelChunkSection.class, PalettedContainerRO.class)
        && original(PalettedContainer.class, boolean.class, Predicate.class)
        && original(NoiseBasedChunkGenerator.class, BiomeGenerationSettings.class, Holder.class)
        && original(BiomeGenerationSettings.class, boolean.class, PlacedFeature.class);
    private final Thread owner = Thread.currentThread();
    private final ChunkAccess[] chunks = new ChunkAccess[9];
    private final int x;
    private final int z;
    private final ChunkGenerator generator;
    private PlacedFeature feature;
    private Boolean decision;

    public DecorationRegion(ChunkGenerator generator, ChunkAccess center) {
        this.generator = generator;
        ChunkPos pos = center.getPos();
        this.x = pos.x;
        this.z = pos.z;
    }

    public static boolean available() {
        return CHUNKS;
    }

    private int index(int cx, int cz) {
        int dx = cx - this.x + 1;
        int dz = cz - this.z + 1;
        return dx >= 0 && dx < 3 && dz >= 0 && dz < 3 && this.owner == Thread.currentThread() ? dx + dz * 3 : -1;
    }

    public ChunkAccess get(int x, int z) {
        int index = this.index(x, z);
        return index < 0 ? null : this.chunks[index];
    }

    public void remember(int x, int z, ChunkAccess chunk) {
        int index = this.index(x, z);
        if (index >= 0 && chunk != null && chunk.getClass() == ProtoChunk.class) this.chunks[index] = chunk;
    }

    public static Boolean biomeDecision(PlacementContext context, BlockPos pos) {
        if (!BIOMES || !(context.getLevel() instanceof Access access)) return null;
        DecorationRegion region = access.adrenaline$decoration();
        return region == null ? null : region.check(context, pos);
    }

    private Boolean check(PlacementContext context, BlockPos pos) {
        if (this.owner != Thread.currentThread() || this.feature != null || context.getClass() != PlacementContext.class
            || this.generator != context.generator() || this.generator.getClass() != NoiseBasedChunkGenerator.class
            || (pos.getX() >> 4) != this.x || (pos.getZ() >> 4) != this.z) return null;
        BiomeManager manager = context.getLevel().getBiomeManager();
        if (manager.getClass() != BiomeManager.class || !(manager instanceof AdrenalineBiomeManagerSourceAccess source)
            || source.adrenaline$getNoiseBiomeSource() != context.getLevel()) return null;
        PlacedFeature placed = context.topFeature().orElse(null);
        if (placed == null) return null;
        this.feature = placed;
        this.decision = null;
        try {
            int minX = (pos.getX() - 2) >> 4;
            int maxX = (pos.getX() + 2) >> 4;
            int minZ = (pos.getZ() - 2) >> 4;
            int maxZ = (pos.getZ() + 2) >> 4;
            int low = (pos.getY() - 2) >> 4;
            int high = (pos.getY() + 2) >> 4;
            if (low > high || minX > maxX || minZ > maxZ) return null;
            for (int cx = minX; cx <= maxX; cx++) {
                for (int cz = minZ; cz <= maxZ; cz++) {
                    ChunkAccess chunk = this.get(cx, cz);
                    if (chunk == null) return null;
                    int first = low - chunk.getMinSection();
                    int last = high - chunk.getMinSection();
                    LevelChunkSection[] sections = chunk.getSections();
                    if (first < 0 || last >= sections.length) return null;
                    for (int i = first; i <= last; i++) {
                        LevelChunkSection section = sections[i];
                        if (section.getClass() != LevelChunkSection.class) return null;
                        var biomes = section.getBiomes();
                        if (biomes.getClass() != PalettedContainer.class || biomes.maybeHas(this)) return null;
                    }
                }
            }
            return this.decision;
        } finally {
            this.feature = null;
        }
    }

    @Override
    public boolean test(Holder<Biome> biome) {
        boolean allowed = this.generator.getBiomeGenerationSettings(biome).hasFeature(this.feature);
        if (this.decision == null) this.decision = allowed;
        return this.decision != allowed;
    }

    private static boolean originalBiomeFilter() {
        var filter = FeatureProgramHooks.method(BiomeFilter.class, boolean.class, PlacementContext.class, RandomSource.class, BlockPos.class);
        if (!FeatureProgramHooks.original(filter)) return false;
        var calls = FeatureProgramHooks.calls(BiomeFilter.class, filter.getName());
        if (calls == null) return false;
        String descriptor = Type.getMethodDescriptor(Type.getType(Holder.class), Type.getType(BlockPos.class));
        for (var call : calls) {
            if (!call.desc.equals(descriptor)) continue;
            try {
                return FeatureProgramHooks.original(WorldGenRegion.class.getMethod(call.name, BlockPos.class));
            } catch (NoSuchMethodException exception) {
                return false;
            }
        }
        return false;
    }

    private static boolean original(Class<?> owner, Class<?> result, Class<?>... arguments) {
        boolean found = false;
        for (var method : owner.getMethods()) {
            if (method.getReturnType() == result && Arrays.equals(method.getParameterTypes(), arguments)
                && !method.getName().contains("$")) {
                if (!FeatureProgramHooks.original(method)) return false;
                found = true;
            }
        }
        return found || FeatureProgramHooks.original(FeatureProgramHooks.method(owner, result, arguments));
    }

    private static boolean originalChunkLookups() {
        for (var method : WorldGenRegion.class.getMethods()) {
            if (method.getReturnType() == ChunkAccess.class && method.getParameterCount() >= 3
                && !method.getName().contains("$") && !FeatureProgramHooks.original(method)) return false;
        }
        return true;
    }
}
