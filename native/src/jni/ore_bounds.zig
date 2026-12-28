const c = @import("../core/jni.zig").c;
const ore = @import("../features/ore_bounds.zig");

pub fn test0(env: ?*c.JNIEnv, _: c.jclass, heights: c.jlongArray, bits: c.jint, min_x: c.jint, max_x: c.jint, min_z: c.jint, max_z: c.jint, minimum: c.jint) callconv(.c) c.jint {
    if (heights == null or bits < 1 or bits > 31 or min_x < 0 or min_x > max_x or max_x > 15 or min_z < 0 or min_z > max_z or max_z > 15 or minimum < 0) return -1;
    const f = (env orelse return -1).*.*;
    const len = f.GetArrayLength orelse return -1;
    const acquire = f.GetPrimitiveArrayCritical orelse return -1;
    const release = f.ReleasePrimitiveArrayCritical orelse return -1;
    const count: usize = @intCast(@divTrunc(255, @divTrunc(64, bits)) + 1);
    if (len(env, heights) < count) return -1;
    const data = acquire(env, heights, null) orelse return -1;
    defer release(env, heights, data, c.JNI_ABORT);
    const words: [*]const u64 = @ptrCast(@alignCast(data));
    return if (ore.intersects(words[0..count], @intCast(bits), @intCast(min_x), @intCast(max_x), @intCast(min_z), @intCast(max_z), @intCast(minimum))) 1 else 0;
}

pub fn register() void {
    @export(&test0, .{ .name = "Java_net_fly_adrenaline_natives_NativeOreBounds_test0" });
}
