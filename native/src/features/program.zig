const std = @import("std");

pub const version = 1;
pub const max_instructions = 8192;
pub const max_points = 32;
pub const packet_bytes = 48 + max_points * 4;
pub const target: u32 = 1 << 20;
pub const face_shift = 12;
pub const attach_known: u32 = 1 << 29;
pub const sturdy_known: u32 = 1 << 30;
pub const water_source: u32 = 1 << 27;
pub const waterlogged: u32 = 1 << 28;

pub const Operation = enum(u32) { pair, any, none, not_all, support, sturdy, compose, write, java };

pub const Instruction = extern struct { operation: u32, a: i32, b: i32, c: i32 };

pub const Header = extern struct { format: u32, count: u32, points: u32, reserved: u32 };

pub const Packet = extern struct {
    faces: u32,
    other: u32,
    pc: u32,
    event: u32,
    point: u32,
    face: u32,
    from: u32,
    to: u32,
    resume_pc: u32,
    variant: u32,
    reserved: [2]u32,
    flags: [max_points]u32,
};

fn flags(packet: *const Packet, instruction: Instruction) ?u32 {
    if (instruction.a < 0 or instruction.a >= max_points) return null;
    return packet.flags[@intCast(instruction.a)];
}

fn query(packet: *Packet, pc: usize, pair_end: usize, point: i32, face: i32, kind: u32) i32 {
    packet.pc = @intCast(pc);
    packet.point = @intCast(point);
    packet.face = @intCast(face);
    packet.resume_pc = @intCast(pair_end);
    packet.reserved[0] = @intCast(pair_end);
    packet.event = 3;
    packet.variant = kind;
    return 3;
}

pub fn execute(header: Header, code: []const Instruction, packet: *Packet) i32 {
    if (header.format != version or header.reserved != 0 or header.count != code.len or code.len == 0 or code.len > max_instructions or
        header.points == 0 or header.points > max_points or packet.pc > code.len or packet.faces > 63 or packet.other > 1) return -1;
    var pc: usize = packet.pc;
    var pair_end: usize = packet.reserved[0];
    var operations: usize = 0;
    while (pc < code.len) : (operations += 1) {
        if (operations >= max_instructions) return -1;
        const instruction = code[pc];
        const operation = std.meta.intToEnum(Operation, instruction.operation) catch return -1;
        switch (operation) {
            .pair => {
                if (instruction.a < 0 or instruction.a >= 6 or instruction.b < 0 or instruction.b >= 6 or
                    instruction.c <= pc or instruction.c > code.len) return -1;
                pair_end = @intCast(instruction.c);
                packet.from = @intCast(instruction.a);
                packet.to = @intCast(instruction.b);
                if (packet.other == 0 and ((packet.faces & (@as(u32, 1) << @intCast(instruction.a))) == 0 or
                    (packet.faces & (@as(u32, 1) << @intCast(instruction.b))) != 0))
                {
                    pc = pair_end;
                    continue;
                }
            },
            .any, .none, .not_all => {
                if (instruction.a < 0 or instruction.a >= header.points or instruction.c <= pc or instruction.c > code.len) return -1;
                const value = flags(packet, instruction) orelse return -1;
                if (value & (1 << 31) == 0) {
                    if (pair_end <= pc or pair_end > code.len) return -1;
                    return query(packet, pc, pair_end, instruction.a, 0, 0);
                }
                const mask: u32 = @bitCast(instruction.b);
                const matches = switch (operation) {
                    .any => value & mask != 0,
                    .none => value & mask == 0,
                    .not_all => value & mask != mask,
                    else => unreachable,
                };
                if (!matches) {
                    pc = @intCast(instruction.c);
                    continue;
                }
            },
            .support, .sturdy => {
                if (instruction.a < 0 or instruction.a >= header.points or instruction.b < 0 or instruction.b >= 6 or
                    instruction.c <= pc or instruction.c > code.len) return -1;
                const value = flags(packet, instruction) orelse return -1;
                const known = if (operation == .support) attach_known else sturdy_known;
                var supported = false;
                if (value & known == 0) {
                    if (pair_end <= pc or pair_end > code.len) return -1;
                    if (packet.reserved[1] != pc + 1) return query(packet, pc, pair_end, instruction.a, instruction.b, if (operation == .support) 1 else 2);
                    if (packet.variant > 1) return -1;
                    supported = packet.variant != 0;
                    packet.reserved[1] = 0;
                } else {
                    const shift: u5 = @intCast(instruction.b + @as(i32, if (operation == .support) 0 else 6));
                    supported = value & (@as(u32, 1) << shift) != 0;
                }
                if (supported != (operation == .support)) {
                    pc = @intCast(instruction.c);
                    continue;
                }
            },
            .compose => {
                if (instruction.a < 0 or instruction.a >= header.points or instruction.b < 0 or instruction.b >= 6 or instruction.c < 0 or instruction.c > 255) return -1;
                const value = flags(packet, instruction) orelse return -1;
                const existing = value & target != 0;
                const mask = if (existing) (value >> face_shift) & 63 else @as(u32, @intCast(instruction.c)) & 63;
                const wet = if (existing) value & waterlogged != 0 else instruction.c & 128 != 0 or instruction.c & 64 != 0 and value & water_source != 0;
                packet.variant = mask | (@as(u32, 1) << @intCast(instruction.b)) | @as(u32, if (wet) 64 else 0);
            },
            .write => {
                if (instruction.a < 0 or instruction.a >= header.points or instruction.b < 0 or instruction.b >= 6 or pair_end <= pc or pair_end > code.len) return -1;
                packet.point = @intCast(instruction.a);
                packet.face = @intCast(instruction.b);
                packet.resume_pc = @intCast(pair_end);
                packet.event = 1;
                return 1;
            },
            .java => {
                if (pair_end <= pc or pair_end > code.len) return -1;
                packet.event = 2;
                packet.resume_pc = @intCast(pair_end);
                return 2;
            },
        }
        pc += 1;
    }
    packet.pc = @intCast(pc);
    packet.event = 0;
    return 0;
}
