const std = @import("std");
const noise = @import("../backend/noise_dispatch.zig");
const density = @import("noise.zig");
const read = @import("read.zig");
const noise_types = @import("../noise/types.zig");

pub fn sampleInputs(plan: []const u8, inputs: []f64, x: i32, y: i32, z: i32, width: usize, height: usize, step_xz: i32, step_y: i32) bool {
    @setFloatMode(.strict);
    const count = width * width * height;
    var at: usize = 0;
    var next_slot: usize = 0;
    while (at < plan.len) {
        const slot = read.read_program_u8(plan, &at) orelse return false;
        const op = read.read_program_u8(plan, &at) orelse return false;
        if (slot < next_slot) return false;
        next_slot = @as(usize, slot) + 1;
        const end = next_slot * count;
        if (end > inputs.len) return false;
        const grid = inputs[end - count .. end];
        switch (op) {
            1 => {
                const normal = density.DensityNoise.read(plan, &at) orelse return false;
                const xz_scale = read.read_program_f64(plan, &at) orelse return false;
                const y_scale = read.read_program_f64(plan, &at) orelse return false;
                const expected = read.read_program_f64(plan, &at) orelse return false;
                const horizontal = @as(f64, @floatFromInt(step_xz)) * xz_scale;
                const vertical = @as(f64, @floatFromInt(step_y)) * y_scale;
                noise.normal_grid(normal.first, normal.first_octaves, normal.second, normal.second_octaves, normal.factor, @as(f64, @floatFromInt(x)) * xz_scale, @as(f64, @floatFromInt(y)) * y_scale, @as(f64, @floatFromInt(z)) * xz_scale, horizontal, vertical, horizontal, width, height, width, grid.ptr);
                if (!std.math.isFinite(expected) or !std.math.isFinite(grid[0]) or
                    @abs(expected - grid[0]) > @max(1.0e-12, 16 * std.math.floatEpsAt(f64, grid[0]))) return false;
            },
            30 => {
                const min = read.read_program_u64(plan, &at) orelse return false;
                const max = read.read_program_u64(plan, &at) orelse return false;
                const main = read.read_program_u64(plan, &at) orelse return false;
                if (min == 0 or max == 0 or main == 0) return false;
                const config = noise_types.BlendedNoiseConfig{
                    .xz_multiplier = read.read_program_f64(plan, &at) orelse return false,
                    .y_multiplier = read.read_program_f64(plan, &at) orelse return false,
                    .xz_factor = read.read_program_f64(plan, &at) orelse return false,
                    .y_factor = read.read_program_f64(plan, &at) orelse return false,
                    .smear_scale_multiplier = read.read_program_f64(plan, &at) orelse return false,
                };
                noise.blended_grid(@ptrFromInt(min), @ptrFromInt(max), @ptrFromInt(main), &config, x, y, z, step_xz, step_y, step_xz, width, height, width, grid.ptr);
            },
            else => return false,
        }
    }
    return true;
}
