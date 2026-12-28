pub fn register() void {
    inline for (.{
        @import("runtime.zig"),         @import("noise.zig"),      @import("density.zig"),
        @import("aquifer.zig"),         @import("context.zig"),    @import("surface.zig"),
        @import("geode.zig"),           @import("ore_bounds.zig"), @import("ore_candidates.zig"),
        @import("climate.zig"),         @import("terrain.zig"),    @import("beardifier.zig"),
        @import("feature_program.zig"),
    }) |stage| stage.register();
}
