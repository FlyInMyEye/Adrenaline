const c = @import("../core/jni.zig").c;

fn fillCell(materials: *const [128]i8, toggle: ?*const [128]f64, x: usize, base_y: i32, z: usize, ids: *[4096]i32, updates: *[64]u64, positions: *[128]i32) usize {
    @setFloatMode(.strict);
    var count: usize = 0;
    var steps: i32 = 0;
    var last: i32 = 0;
    for (0..8) |layer| {
        const y = base_y + 7 - @as(i32, @intCast(layer));
        const start = (@as(usize, @intCast(y & 15)) << 8) | (z << 4) | x;
        const ore_height = y >= -60 and y <= 50;
        const codes = materials[layer * 16 ..][0..16];
        const solid = @as(u128, @bitCast(codes.*)) == 0;
        if (solid) {
            inline for (0..4) |dz| @memset(ids[start + dz * 16 ..][0..4], 1);
            if (!ore_height) continue;
        }
        for (0..16) |i| {
            const kind = codes[i] & 3;
            if (!solid) {
                const offset = start | ((i & 3) << 4) | (i >> 2);
                if (kind == 1) continue;
                ids[offset] = if (kind == 0) 1 else kind;
                if (kind >= 2 and codes[i] & 4 != 0) {
                    updates[offset >> 6] |= @as(u64, 1) << @truncate(offset);
                }
            }
            if (!ore_height or kind != 0) continue;
            const index = layer * 16 + i;
            last = @intCast(index);
            steps += 1;
            const values = toggle orelse continue;
            const vein = values[index];
            if (@abs(vein) < 0.4000000059604645 or (if (vein > 0) y < 0 else y > -8)) continue;
            positions[count] = (steps << 8) | last;
            count += 1;
            steps = 0;
        }
    }
    if (steps != 0) {
        positions[count] = @as(i32, -2147483648) | (steps << 8) | last;
        count += 1;
    }
    return count;
}

fn fillCell0(env: ?*c.JNIEnv, _: c.jclass, materials: c.jbyteArray, toggle: c.jdoubleArray, x: c.jint, y: c.jint, z: c.jint, ids: c.jintArray, updates: c.jlongArray, positions: c.jintArray) callconv(.c) c.jint {
    if (x < 0 or x > 12 or x & 3 != 0 or z < 0 or z > 12 or z & 3 != 0 or y & 7 != 0) return -1;
    if (materials == null or ids == null or updates == null or positions == null) return -1;
    const f = (env orelse return -1).*.*;
    const len = f.GetArrayLength orelse return -1;
    const get_bytes = f.GetByteArrayRegion orelse return -1;
    const get_doubles = f.GetDoubleArrayRegion orelse return -1;
    const set_ints = f.SetIntArrayRegion orelse return -1;
    const acquire = f.GetPrimitiveArrayCritical orelse return -1;
    const release = f.ReleasePrimitiveArrayCritical orelse return -1;
    if (len(env, materials) < 128 or len(env, ids) < 4096 or len(env, updates) < 64 or len(env, positions) < 128 or
        (toggle != null and len(env, toggle) < 128)) return -1;
    var codes: [128]i8 = undefined;
    var veins: [128]f64 = undefined;
    var result: [128]i32 = undefined;
    get_bytes(env, materials, 0, 128, &codes);
    const check_ore = toggle != null and y >= -64 and y <= 50;
    if (check_ore) get_doubles(env, toggle, 0, 128, &veins);
    const n = cell: {
        const blocks = acquire(env, ids, null) orelse return -1;
        defer release(env, ids, blocks, 0);
        const fluids = acquire(env, updates, null) orelse return -1;
        defer release(env, updates, fluids, 0);
        break :cell fillCell(&codes, if (check_ore) &veins else null, @intCast(x), y, @intCast(z), @ptrCast(@alignCast(blocks)), @ptrCast(@alignCast(fluids)), &result);
    };
    if (n != 0) set_ints(env, positions, 0, @intCast(n), &result);
    return @intCast(n);
}

pub fn register() void {
    @export(&fillCell0, .{ .name = "Java_net_fly_adrenaline_natives_NativeTerrainSampler_fillCell0" });
}
