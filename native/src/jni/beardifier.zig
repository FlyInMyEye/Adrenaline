const c = @import("../core/jni.zig").c;

const Kind = enum(i32) { bury, thin, box, encapsulate, junction };

const Piece = extern struct {
    kind: i32,
    min_x: i32,
    min_y: i32,
    min_z: i32,
    max_x: i32,
    max_y: i32,
    max_z: i32,
};

const Kernel = [24 * 24 * 24]f32;

fn distance(value: i32, min: i32, max: i32) i32 {
    return @max(0, min - value, value - max);
}

fn bury(x: i32, y: i32, z: i32, scale: f64) f64 {
    @setFloatMode(.strict);
    const dx = @as(f64, @floatFromInt(x)) * scale;
    const dy = @as(f64, @floatFromInt(y)) * 0.5;
    const dz = @as(f64, @floatFromInt(z)) * scale;
    return @max(0.0, 1.0 - @sqrt(dx * dx + dy * dy + dz * dz) / 6.0);
}

fn beard(kernel: *const Kernel, x: i32, y: i32, z: i32, dy: i32) f64 {
    @setFloatMode(.strict);
    const index: usize = @intCast(((z + 12) * 24 + x + 12) * 24 + y + 12);
    const dx: f64 = @floatFromInt(x);
    const h = @as(f64, @floatFromInt(dy)) + 0.5;
    const dz: f64 = @floatFromInt(z);
    const square = (dx * dx + h * h + dz * dz) * 0.5;
    const estimate: f64 = @bitCast(6910469410427058090 - (@as(u64, @bitCast(square)) >> 1));
    const inv = estimate * (1.5 - 0.5 * square * estimate * estimate);
    return -h * inv * 0.5 * kernel[index];
}

fn fill(pieces: []const Piece, kernel: *const Kernel, x: i32, y: i32, z: i32, out: *[128]f64) bool {
    @setFloatMode(.strict);
    @memset(out, 0);
    for (pieces) |p| {
        if (@max(@abs(p.min_x), @abs(p.min_y), @abs(p.min_z), @abs(p.max_x), @abs(p.max_y), @abs(p.max_z)) > 0x10000000 or
            p.kind < 0 or p.kind > @intFromEnum(Kind.junction)) return false;
        const kind: Kind = @enumFromInt(p.kind);
        const point = kind == .junction;
        const volume = kind == .box or kind == .encapsulate;
        const max_y = if (volume) p.max_y else p.min_y;
        if (x + 3 < p.min_x - 12 or x > p.max_x + 11 or z + 3 < p.min_z - 12 or z > p.max_z + 11 or
            y + 7 < p.min_y - 12 or y > max_y + 11) continue;
        var xs: [4]i32 = undefined;
        var zs: [4]i32 = undefined;
        inline for (0..4) |i| {
            const ix = x + @as(i32, i);
            const iz = z + @as(i32, i);
            xs[i] = if (point) ix - p.min_x else distance(ix, p.min_x, p.max_x);
            zs[i] = if (point) iz - p.min_z else distance(iz, p.min_z, p.max_z);
        }
        for (0..8) |layer| {
            const iy = y + 7 - @as(i32, @intCast(layer));
            const dy = iy - p.min_y;
            const sy = if (volume) distance(iy, p.min_y, p.max_y) else dy;
            if (sy < -12 or sy >= 12) continue;
            for (xs, 0..) |sx, i| {
                if (sx < -12 or sx >= 12) continue;
                for (zs, 0..) |sz, j| {
                    if (sz < -12 or sz >= 12) continue;
                    out[layer * 16 + i * 4 + j] += switch (kind) {
                        .bury => bury(sx, sy, sz, 1.0),
                        .thin, .box => beard(kernel, sx, sy, sz, dy) * 0.8,
                        .junction => beard(kernel, sx, sy, sz, dy) * 0.4,
                        .encapsulate => bury(sx, sy, sz, 0.5) * 0.8,
                    };
                }
            }
        }
    }
    return true;
}

fn fill0(env: ?*c.JNIEnv, _: c.jclass, pieces: c.jobject, kernel: c.jobject, x: c.jint, y: c.jint, z: c.jint, output: c.jobject, offset: c.jint) callconv(.c) c.jboolean {
    if (pieces == null or kernel == null or output == null or offset < 0 or @max(@abs(x), @abs(y), @abs(z)) > 0x10000000) return c.JNI_FALSE;
    const f = (env orelse return c.JNI_FALSE).*.*;
    const capacity = f.GetDirectBufferCapacity orelse return c.JNI_FALSE;
    const address = f.GetDirectBufferAddress orelse return c.JNI_FALSE;
    const bytes = capacity(env, pieces);
    if (bytes <= 0 or bytes > 0x7fffffff or @mod(bytes, @sizeOf(Piece)) != 0 or capacity(env, kernel) != @sizeOf(Kernel) or
        capacity(env, output) < @as(i64, offset) + @sizeOf([128]f64)) return c.JNI_FALSE;
    const data = address(env, pieces) orelse return c.JNI_FALSE;
    const weights = address(env, kernel) orelse return c.JNI_FALSE;
    const base = address(env, output) orelse return c.JNI_FALSE;
    const result = @as([*]u8, @ptrCast(base)) + @as(usize, @intCast(offset));
    if (@intFromPtr(data) % 4 != 0 or @intFromPtr(weights) % 4 != 0 or @intFromPtr(result) % 8 != 0) return c.JNI_FALSE;
    const source: [*]const Piece = @ptrCast(@alignCast(data));
    return @intFromBool(fill(source[0 .. @as(usize, @intCast(bytes)) / @sizeOf(Piece)], @ptrCast(@alignCast(weights)), x, y, z, @ptrCast(@alignCast(result))));
}

pub fn register() void {
    @export(&fill0, .{ .name = "Java_net_fly_adrenaline_natives_NativeBeardifier_fill0" });
}
