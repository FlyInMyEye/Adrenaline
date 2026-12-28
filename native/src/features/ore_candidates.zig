const std = @import("std");
const Vec = @import("../core/vectors.zig").Vec4;

pub const max_cells = 262144;
threadlocal var seen: [max_cells / 64]u64 = undefined;

pub fn candidates(spheres: []const f64, min_x: i32, min_y: i32, min_z: i32, width: usize, height: usize, build_min: i32, build_max: i32, output: []i32) ?usize {
    @setFloatMode(.strict);
    const cells = width * width * height;
    if (cells == 0 or cells > max_cells or output.len < cells) return null;
    @memset(seen[0 .. (cells + 63) / 64], 0);
    var written: usize = 0;
    var sphere: usize = 0;
    while (sphere < spheres.len) : (sphere += 4) {
        const radius = spheres[sphere + 3];
        if (radius < 0) continue;
        if (!std.math.isFinite(radius) or radius == 0) return null;
        const cx = spheres[sphere];
        const cy = spheres[sphere + 1];
        const cz = spheres[sphere + 2];
        const x0 = @max(min_x, floor(cx - radius) orelse return null);
        const y0 = @max(min_y, floor(cy - radius) orelse return null);
        const z0 = @max(min_z, floor(cz - radius) orelse return null);
        const x1 = @max(x0, floor(cx + radius) orelse return null);
        const y1 = @max(y0, floor(cy + radius) orelse return null);
        const z1 = @max(z0, floor(cz + radius) orelse return null);
        if (@as(i64, x1) - x0 > 256 or @as(i64, y1) - y0 > 256 or @as(i64, z1) - z0 > 256) return null;
        var x = x0;
        while (x <= x1) : (x += 1) {
            const dx = (@as(f64, @floatFromInt(x)) + 0.5 - cx) / radius;
            const xx = dx * dx;
            if (xx >= 1) continue;
            var y = y0;
            while (y <= y1) : (y += 1) {
                const dy = (@as(f64, @floatFromInt(y)) + 0.5 - cy) / radius;
                const xy = xx + dy * dy;
                if (xy >= 1 or y < build_min or y >= build_max) continue;
                var z = z0;
                while (@as(i64, z) + 3 <= z1) : (z += 4) {
                    const zs: Vec = .{ @floatFromInt(z), @floatFromInt(z + 1), @floatFromInt(z + 2), @floatFromInt(z + 3) };
                    const dz = ((zs + @as(Vec, @splat(0.5))) - @as(Vec, @splat(cz))) / @as(Vec, @splat(radius));
                    const keep = @as(Vec, @splat(xy)) + dz * dz < @as(Vec, @splat(1));
                    inline for (0..4) |lane| {
                        if (keep[lane]) tryPoint(x, y, z + @as(i32, @intCast(lane)), min_x, min_y, min_z, width, height, output, &written) orelse return null;
                    }
                }
                while (z <= z1) : (z += 1) {
                    const dz = (@as(f64, @floatFromInt(z)) + 0.5 - cz) / radius;
                    if (xy + dz * dz < 1) tryPoint(x, y, z, min_x, min_y, min_z, width, height, output, &written) orelse return null;
                }
            }
        }
    }
    return written;
}

fn floor(value: f64) ?i32 {
    if (!std.math.isFinite(value) or value <= -2147483648 or value >= 2147483646) return null;
    const integer: i32 = @intFromFloat(value);
    return integer - @as(i32, @intFromBool(value < @as(f64, @floatFromInt(integer))));
}

fn tryPoint(x: i32, y: i32, z: i32, min_x: i32, min_y: i32, min_z: i32, width: usize, height: usize, output: []i32, written: *usize) ?void {
    const lx = @as(i64, x) - min_x;
    const ly = @as(i64, y) - min_y;
    const lz = @as(i64, z) - min_z;
    if (lx < 0 or ly < 0 or lz < 0 or lx >= width or ly >= height or lz >= width) return null;
    const index = @as(usize, @intCast(lx)) + @as(usize, @intCast(ly)) * width + @as(usize, @intCast(lz)) * width * height;
    const mask = @as(u64, 1) << @as(u6, @intCast(index & 63));
    if (seen[index >> 6] & mask != 0) return;
    seen[index >> 6] |= mask;
    output[written.*] = @intCast(lx | (ly << 7) | (lz << 14));
    written.* += 1;
}
