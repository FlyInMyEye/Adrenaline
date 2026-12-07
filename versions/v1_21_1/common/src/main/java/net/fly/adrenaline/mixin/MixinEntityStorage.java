package net.fly.adrenaline.mixin;

import java.util.concurrent.Executor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EntityStorage.class)
public abstract class MixinEntityStorage {

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/thread/ProcessorMailbox;create(Ljava/util/concurrent/Executor;Ljava/lang/String;)Lnet/minecraft/util/thread/ProcessorMailbox;"), index = 0)
    private Executor adrenaline$queueEntityDeserialization(Executor executor) {
        return executor instanceof MinecraftServer server
            ? task -> server.tell(new TickTask(server.getTickCount(), task)) : executor;
    }
}
