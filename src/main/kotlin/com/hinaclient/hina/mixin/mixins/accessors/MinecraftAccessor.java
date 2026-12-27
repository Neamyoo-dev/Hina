package com.hinaclient.hina.mixin.mixins.accessors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("screen")
    @Mutable
    void miohr$setScreenDirect(Screen screen);

    @Invoker("startAttack")
    boolean miohr$startAttack();
}
