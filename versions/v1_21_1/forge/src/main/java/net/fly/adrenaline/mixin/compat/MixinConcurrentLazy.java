package net.fly.adrenaline.mixin.compat;

import java.util.function.Supplier;
import net.minecraftforge.common.util.ClearableLazy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ClearableLazy.Concurrent.class, remap = false)
public abstract class MixinConcurrentLazy<T> {

    @Shadow @Final private Object lock;
    @Shadow @Final private Supplier<T> supplier;
    @Shadow private volatile T instance;

    @Overwrite(remap = false)
    public final T get() {
        T current = this.instance;
        if (current == null) {
            synchronized (this.lock) {
                current = this.instance;
                if (current == null) {
                    this.instance = current = this.supplier.get();
                }
            }
        }
        return current;
    }
}
