package com.geolab.mixin;

import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Client-only constant-time queue depth for the five-second diagnostic sample. */
@Mixin(ClientLevel.class)
public interface ScientificClientLightQueueAccessor {
    @Accessor("lightUpdateQueue")
    Deque<Runnable> geolab$lightUpdateQueue();
}
