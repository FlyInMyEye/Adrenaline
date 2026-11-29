package net.fly.adrenaline.client;

public final class WorldLoadStatus {

    private WorldLoadStatus() {
    }

    public static String text() {
        if (WorldCreationContextWaiter.isPreparing()) {
            return "Adrenaline preparing context " + "-\\|/".charAt((int) (System.currentTimeMillis() / 150L % 4));
        }
        if (BackgroundWorldSave.isRunning()) {
            return "Adrenaline saving world...";
        }
        return null;
    }
}
