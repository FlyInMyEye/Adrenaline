package net.fly.adrenaline.util;

import com.mojang.math.OctahedralGroup;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;

public final class WorldgenCacheInitialization {

    private static boolean octahedralGroupsInitialized;

    private WorldgenCacheInitialization() {
    }

    public static synchronized void initializeSharedCaches() {
        if (octahedralGroupsInitialized) {
            return;
        }

        for (OctahedralGroup group : OctahedralGroup.values()) {
            for (Direction direction : Direction.values()) {
                group.rotate(direction);
            }
            for (FrontAndTop frontAndTop : FrontAndTop.values()) {
                group.rotate(frontAndTop);
            }
        }
        octahedralGroupsInitialized = true;
    }
}
