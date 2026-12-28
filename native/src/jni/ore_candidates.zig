const c = @import("../core/jni.zig").c;
const ore = @import("../features/ore_candidates.zig");

pub fn generate0(env: ?*c.JNIEnv, _: c.jclass, spheres: c.jdoubleArray, min_x: c.jint, min_y: c.jint, min_z: c.jint, width: c.jint, height: c.jint, build_min: c.jint, build_max: c.jint, output: c.jintArray) callconv(.c) c.jint {
    if (spheres == null or output == null or width < 1 or width > 128 or height < 1 or height > 128 or build_min >= build_max) return -1;
    const cells: usize = @as(usize, @intCast(width)) * @as(usize, @intCast(width)) * @as(usize, @intCast(height));
    if (cells > ore.max_cells) return -1;
    const f = (env orelse return -1).*.*;
    const len = f.GetArrayLength orelse return -1;
    const read = f.GetDoubleArrayRegion orelse return -1;
    const failed = f.ExceptionCheck orelse return -1;
    const acquire = f.GetPrimitiveArrayCritical orelse return -1;
    const release = f.ReleasePrimitiveArrayCritical orelse return -1;
    const count = len(env, spheres);
    if (count < 4 or count > 512 or @mod(count, 4) != 0 or len(env, output) < cells) return -1;
    var prepared: [512]f64 = undefined;
    read(env, spheres, 0, count, &prepared);
    if (failed(env) != 0) return -1;
    const data = acquire(env, output, null) orelse return -1;
    defer release(env, output, data, 0);
    const target: [*]i32 = @ptrCast(@alignCast(data));
    const result = ore.candidates(prepared[0..@intCast(count)], min_x, min_y, min_z, @intCast(width), @intCast(height), build_min, build_max, target[0..cells]) orelse return -1;
    return @intCast(result);
}

pub fn register() void {
    @export(&generate0, .{ .name = "Java_net_fly_adrenaline_natives_NativeOreCandidates_generate0" });
}
