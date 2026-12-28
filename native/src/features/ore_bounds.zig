pub fn intersects(words: []const u64, bits: u6, min_x: usize, max_x: usize, min_z: usize, max_z: usize, minimum: u32) bool {
    const per_word = 64 / @as(usize, bits);
    const mask = (@as(u64, 1) << bits) - 1;
    for (min_z..max_z + 1) |z| {
        for (min_x..max_x + 1) |x| {
            const index = z * 16 + x;
            const shift: u6 = @intCast((index % per_word) * bits);
            if (((words[index / per_word] >> shift) & mask) >= minimum) return true;
        }
    }
    return false;
}
