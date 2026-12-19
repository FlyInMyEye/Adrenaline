package net.fly.adrenaline.worldgen;

public interface AdrenalineNoiseChunkCoordinateAccess {

    void adrenaline$updateYCoordinate(int blockY);

    void adrenaline$updateXCoordinate(int blockX);

    void adrenaline$updateZCoordinate(int blockZ);

    void adrenaline$advanceCellPosition(int index, int steps);
}
