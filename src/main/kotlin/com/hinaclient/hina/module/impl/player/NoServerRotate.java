package com.hinaclient.hina.module.impl.player;

import com.hinaclient.hina.MioHr;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import net.minecraft.world.entity.PositionMoveRotation;

/** Keeps the local player's view when a server position or rotation packet is applied. */
public final class NoServerRotate extends Module {
    public NoServerRotate() {
        super("NoServerRotate", Category.HACKS);
    }

    public static boolean isActive() {
        Module module = MioHr.getINSTANCE().moduleManager.getModuleByName("NoServerRotate");
        return module != null && module.isEnabled();
    }

    public static PositionMoveRotation keepView(PositionMoveRotation previous, PositionMoveRotation resolved) {
        // Resolve first so relative position flags and ROTATE_DELTA still use the server's rotation.
        return resolved.withRotation(previous.yRot(), previous.xRot());
    }
}
