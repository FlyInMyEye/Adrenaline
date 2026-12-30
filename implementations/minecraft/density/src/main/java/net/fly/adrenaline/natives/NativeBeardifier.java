package net.fly.adrenaline.natives;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.fly.adrenaline.compat.SurfacePipelineCompatibility;
import net.fly.adrenaline.natives.AdrenalineNatives.Feature;
import net.fly.adrenaline.worldgen.AdrenalineCellGridAccess;
import net.fly.adrenaline.worldgen.SurfaceRuleHooks;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.objectweb.asm.Type;

public final class NativeBeardifier {

    private static final int BURY = 0;
    private static final int THIN = 1;
    private static final int BOX = 2;
    private static final int ENCAPSULATE = 3;
    private static final int JUNCTION = 4;
    private static final int PIECE_BYTES = 7 * Integer.BYTES;
    private static final boolean EVALUATION_HOOKS = evaluationHooks(Beardifier.class);
    private static final boolean MATH_HOOKS = evaluationHooks(Mth.class);

    private final ByteBuffer pieces;
    private final ByteBuffer kernel;

    private NativeBeardifier(ByteBuffer pieces, ByteBuffer kernel) {
        this.pieces = pieces;
        this.kernel = kernel;
    }

    public static boolean hasEvaluationHooks() {
        return EVALUATION_HOOKS || MATH_HOOKS;
    }

    private static boolean evaluationHooks(Class<?> type) {
        for (var method : type.getDeclaredMethods()) {
            if (method.getReturnType() == double.class && SurfaceRuleHooks.hooked(type,
                method.getName() + Type.getMethodDescriptor(method))) return true;
        }
        return false;
    }

    public static ByteBuffer kernel(float[] values) {
        if (values.length != 24 * 24 * 24) return null;
        ByteBuffer data = ByteBuffer.allocateDirect(values.length * Float.BYTES).order(ByteOrder.nativeOrder());
        data.asFloatBuffer().put(values);
        return data;
    }

    public static NativeBeardifier create(Beardifier.Rigid[] pieces, JigsawJunction[] junctions, TerrainAdjustment encapsulate, ByteBuffer kernel) {
        if (kernel == null || !AdrenalineNatives.isAvailable(Feature.BEARDIFIER)
            || MATH_HOOKS
            || SurfacePipelineCompatibility.hasForeignHooks(BoundingBox.class)
            || SurfacePipelineCompatibility.hasForeignHooks(JigsawJunction.class)) return null;
        long bytes = ((long) pieces.length + junctions.length) * PIECE_BYTES;
        if (bytes == 0 || bytes > Integer.MAX_VALUE) return null;
        ByteBuffer data = ByteBuffer.allocateDirect((int) bytes).order(ByteOrder.nativeOrder());
        for (Beardifier.Rigid piece : pieces) {
            TerrainAdjustment adjustment = piece.terrainAdjustment();
            if (adjustment == TerrainAdjustment.NONE) continue;
            int kind;
            if (adjustment == TerrainAdjustment.BURY) kind = BURY;
            else if (adjustment == TerrainAdjustment.BEARD_THIN) kind = THIN;
            else if (adjustment == TerrainAdjustment.BEARD_BOX) kind = BOX;
            else if (adjustment == encapsulate) kind = ENCAPSULATE;
            else return null;

            BoundingBox box = piece.box();
            if (box.getClass() != BoundingBox.class) return null;
            int y = box.minY() + (kind == ENCAPSULATE ? 0 : piece.groundLevelDelta());
            data.putInt(kind).putInt(box.minX()).putInt(y).putInt(box.minZ())
                .putInt(box.maxX()).putInt(box.maxY()).putInt(box.maxZ());
        }
        for (JigsawJunction junction : junctions) {
            if (junction.getClass() != JigsawJunction.class) return null;
            int x = junction.getSourceX();
            int y = junction.getSourceGroundY();
            int z = junction.getSourceZ();
            data.putInt(JUNCTION).putInt(x).putInt(y).putInt(z).putInt(x).putInt(y).putInt(z);
        }
        return data.position() == 0 ? null : new NativeBeardifier(data.flip().slice(), kernel);
    }

    public boolean fill(AdrenalineCellGridAccess grid, ByteBuffer output, int offset) {
        if (!AdrenalineNatives.isAvailable(Feature.BEARDIFIER)) return false;
        long startedNanos = NativeRuntimeStats.begin(NativeRuntimeStats.Stage.BEARDIFIER);
        try {
            return NativeRuntimeStats.record(Feature.BEARDIFIER, fill0(pieces, kernel, grid.adrenaline$getCellStartBlockX(),
                grid.adrenaline$getCellStartBlockY(), grid.adrenaline$getCellStartBlockZ(), output, offset));
        } catch (LinkageError | RuntimeException exception) {
            AdrenalineNatives.disable(Feature.BEARDIFIER, exception);
            return false;
        } finally {
            NativeRuntimeStats.end(NativeRuntimeStats.Stage.BEARDIFIER, startedNanos);
        }
    }

    private static native boolean fill0(ByteBuffer pieces, ByteBuffer kernel, int x, int y, int z, ByteBuffer output, int offset);
}
