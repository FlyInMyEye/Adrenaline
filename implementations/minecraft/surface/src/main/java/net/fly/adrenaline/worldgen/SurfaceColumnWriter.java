package net.fly.adrenaline.worldgen;

import java.lang.invoke.MethodType;
import java.util.Arrays;
import net.fly.adrenaline.compat.SurfacePipelineCompatibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceSystem;

final class SurfaceColumnWriter {

    private static final boolean ORIGINAL_WRITE = originalWrite();
    private static final boolean ORIGINAL_HEIGHTMAP = !SurfacePipelineCompatibility.hasBlockStorageHooks(Heightmap.class);

    private final ChunkAccess chunk;
    private final LevelChunkSection[] sections;
    private final Heightmap[] heightmaps;
    private final Object status;
    private final int minY;
    private final int maxY;

    private SurfaceColumnWriter(ChunkAccess chunk, Heightmap[] heightmaps) {
        this.chunk = chunk;
        this.sections = chunk.getSections();
        this.heightmaps = heightmaps;
        this.status = SurfaceVersionAccess.status(chunk);
        this.minY = chunk.getMinBuildHeight();
        this.maxY = chunk.getMaxBuildHeight();
    }

    static SurfaceColumnWriter create(Object original, ChunkAccess chunk) {
        if ((chunk.getMinBuildHeight() & 15) != 0 || chunk.getClass() != ProtoChunk.class || original.getClass().getEnclosingClass() != SurfaceSystem.class
            || SurfacePipelineCompatibility.hasForeignHooks(original.getClass())
            || SurfacePipelineCompatibility.hasBlockReadHooks(chunk.getClass())
            || SurfaceVersionAccess.lightingStarted(chunk)
            || chunk.getHeightAccessorForGeneration().getMinBuildHeight() != chunk.getMinBuildHeight()
            || chunk.getHeightAccessorForGeneration().getMaxBuildHeight() != chunk.getMaxBuildHeight()) return null;
        if (!ORIGINAL_WRITE) return null;
        var types = SurfaceVersionAccess.heightmaps(chunk);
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
                return !SurfaceRuleHooks.hookedOutsideGuard(ProtoChunk.class, method.getName()
                    + MethodType.methodType(method.getReturnType(), method.getParameterTypes()).descriptorString(), SurfaceVersionAccess.class, "lightingStarted");
            }
        }
        return false;
    }

    boolean canFillSpan(MutableBlockPos position, int top, BlockState state) {
        if (!ORIGINAL_HEIGHTMAP || SurfaceVersionAccess.status(this.chunk) != this.status || top >= this.maxY
            || state.isAir() || !state.getFluidState().isEmpty()) return false;
        int x = position.getX() & 15;
        int z = position.getZ() & 15;
        for (Heightmap heightmap : this.heightmaps) {
            if (heightmap.getClass() != Heightmap.class || top + 1 >= heightmap.getFirstAvailable(x, z)) return false;
        }
        return true;
    }

    boolean set(MutableBlockPos position, int y, BlockState state) {
        if (SurfaceVersionAccess.status(this.chunk) != this.status) return false;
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
