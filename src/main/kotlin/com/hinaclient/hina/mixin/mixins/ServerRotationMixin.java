package com.hinaclient.hina.mixin.mixins;

import com.hinaclient.hina.module.impl.player.NoServerRotate;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

@Mixin(ClientPacketListener.class)
public abstract class ServerRotationMixin {
    // This helper is also used for other entities' teleports; only protect the local player.
    // Wrap both calls to preserve the current rotation and the previous frame's rotation.
    @WrapOperation(method = "setValuesFromPositionPacket", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/PositionMoveRotation;calculateAbsolute(Lnet/minecraft/world/entity/PositionMoveRotation;Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)Lnet/minecraft/world/entity/PositionMoveRotation;"), require = 2)
    private static PositionMoveRotation hina$keepTeleportView(PositionMoveRotation previous, PositionMoveRotation change,
                                                              Set<Relative> relatives, Operation<PositionMoveRotation> original,
                                                              @Local(argsOnly = true) Entity entity) {
        PositionMoveRotation resolved = original.call(previous, change, relatives);
        Minecraft client = Minecraft.getInstance();
        return client.player == entity && NoServerRotate.isActive() ? NoServerRotate.keepView(previous, resolved) : resolved;
    }

    @WrapOperation(method = "handleRotatePlayer", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/PositionMoveRotation;calculateAbsolute(Lnet/minecraft/world/entity/PositionMoveRotation;Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)Lnet/minecraft/world/entity/PositionMoveRotation;"))
    private PositionMoveRotation hina$keepPacketView(PositionMoveRotation previous, PositionMoveRotation change,
                                                      Set<Relative> relatives, Operation<PositionMoveRotation> original) {
        PositionMoveRotation resolved = original.call(previous, change, relatives);
        return NoServerRotate.isActive() ? NoServerRotate.keepView(previous, resolved) : resolved;
    }

    @WrapWithCondition(method = "handleRotatePlayer", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;setOldRot()V"))
    private boolean hina$preserveViewInterpolation(Player player) {
        return !NoServerRotate.isActive();
    }
}
