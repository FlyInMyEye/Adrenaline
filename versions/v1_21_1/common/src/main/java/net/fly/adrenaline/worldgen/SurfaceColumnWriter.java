package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.Arrays;
import net.fly.adrenaline.compat.SurfacePipelineCompatibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceSystem;

final class SurfaceColumnWriter {

    private static final boolean ORIGINAL_WRITE = originalWrite();

    private final ChunkAccess chunk;
    private final LevelChunkSection[] sections;
    private final Heightmap[] heightmaps;
    private final ChunkStatus status;
    private final int minY;
    private final int maxY;

    private SurfaceColumnWriter(ChunkAccess chunk, Heightmap[] heightmaps) {
        this.chunk = chunk;
        this.sections = chunk.getSections();
        this.heightmaps = heightmaps;
        this.status = chunk.getPersistedStatus();
        this.minY = chunk.getMinBuildHeight();
        this.maxY = chunk.getMaxBuildHeight();
    }

    static SurfaceColumnWriter create(Object original, ChunkAccess chunk) {
        if ((chunk.getMinBuildHeight() & 15) != 0 || chunk.getClass() != ProtoChunk.class || original.getClass().getEnclosingClass() != SurfaceSystem.class
            || SurfacePipelineCompatibility.hasForeignHooks(original.getClass())
            || SurfacePipelineCompatibility.hasBlockReadHooks(chunk.getClass())
            || chunk.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT)
            || chunk.getHeightAccessorForGeneration().getMinBuildHeight() != chunk.getMinBuildHeight()
            || chunk.getHeightAccessorForGeneration().getMaxBuildHeight() != chunk.getMaxBuildHeight()) return null;
        if (!ORIGINAL_WRITE) return null;
        var types = chunk.getPersistedStatus().heightmapsAfter();
        Heightmap[] heightmaps = new Heightmap[types.size()];
        int index = 0;
        for (Heightmap.Types type : types) {
            Heightmap found = null;
            for (var entry : chunk.getHeightmaps()) if (entry.getKey() == type) { found = entry.getValue(); break; }
            if (found == null) return null;
            heightmaps[index++] = found;
        }
        return new SurfaceColumnWriter(chunk, heightmaps);
    }

    private static boolean originalWrite() {
        for (var method : ProtoChunk.class.getDeclaredMethods()) {
            if (method.getReturnType() == BlockState.class && Arrays.equals(method.getParameterTypes(),
                new Class<?>[] {BlockPos.class, BlockState.class, boolean.class})) {
                return !SurfaceRuleHooks.hooked(ProtoChunk.class, method.getName()
                    + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString());
            }
        }
        return false;
    }

    boolean set(MutableBlockPos position, int y, BlockState state) {
        if (this.chunk.getPersistedStatus() != this.status) return false;
        if (y < this.minY || y >= this.maxY) return true;
        int x = position.getX() & 15;
        int z = position.getZ() & 15;
        position.setY(y);
        LevelChunkSection section = this.sections[(y - this.minY) >> 4];
        if (!section.hasOnlyAir() || !state.is(Blocks.AIR)) {
            section.setBlockState(x, y & 15, z, state);
            for (Heightmap heightmap : this.heightmaps) heightmap.update(x, y, z, state);
        }
        if (!state.getFluidState().isEmpty()) this.chunk.markPosForPostprocessing(position);
        return true;
    }
}
