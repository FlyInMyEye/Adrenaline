const c = @import("../core/jni.zig").c;
const feature = @import("../features/program.zig");

pub fn execute0(env: ?*c.JNIEnv, _: c.jclass, program: c.jobject, packet: c.jobject) callconv(.c) c.jint {
    if (program == null or packet == null) return -1;
    const f = (env orelse return -1).*.*;
    const address = f.GetDirectBufferAddress orelse return -1;
    const capacity = f.GetDirectBufferCapacity orelse return -1;
    const program_size = capacity(env, program);
    if (program_size < @sizeOf(feature.Header) or capacity(env, packet) < feature.packet_bytes) return -1;
    const raw = address(env, program) orelse return -1;
    const output = address(env, packet) orelse return -1;
    if (@intFromPtr(raw) % @alignOf(feature.Header) != 0 or @intFromPtr(output) % @alignOf(feature.Packet) != 0) return -1;
    const header: *const feature.Header = @ptrCast(@alignCast(raw));
    if (header.count == 0 or header.count > feature.max_instructions or
        @as(u64, header.count) * @sizeOf(feature.Instruction) + @sizeOf(feature.Header) > @as(u64, @intCast(program_size))) return -1;
    const bytes: [*]const u8 = @ptrCast(raw);
    const code: [*]const feature.Instruction = @ptrCast(@alignCast(bytes + @sizeOf(feature.Header)));
    const data: *feature.Packet = @ptrCast(@alignCast(output));
    return feature.execute(header.*, code[0..header.count], data);
}

pub fn register() void {
    @export(&execute0, .{ .name = "Java_net_fly_adrenaline_natives_NativeFeatureSampler_execute0" });
}
