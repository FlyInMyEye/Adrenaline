package net.fly.adrenaline.platform;

public record MinecraftVersion(int major, int minor, int patch) implements Comparable<MinecraftVersion> {

    public MinecraftVersion {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("Negative Minecraft version component");
        }
    }

    public static MinecraftVersion parse(String version) {
        if (!version.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")) {
            throw new IllegalArgumentException("Invalid Minecraft release version: " + version);
        }
        String[] parts = version.split("\\.");
        return new MinecraftVersion(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
            parts.length == 3 ? Integer.parseInt(parts[2]) : 0);
    }

    @Override
    public int compareTo(MinecraftVersion other) {
        int result = Integer.compare(this.major, other.major);
        if (result == 0) result = Integer.compare(this.minor, other.minor);
        return result == 0 ? Integer.compare(this.patch, other.patch) : result;
    }

    @Override
    public String toString() {
        return this.major + "." + this.minor + (this.patch == 0 ? "" : "." + this.patch);
    }
}
