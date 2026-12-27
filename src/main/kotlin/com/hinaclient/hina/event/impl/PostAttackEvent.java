package com.hinaclient.hina.event.impl;

import com.hinaclient.hina.event.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Fired after the uncancelled vanilla client attack path has run. */
public class PostAttackEvent extends Event {
    private final Player player;
    private final Entity target;

    public PostAttackEvent(Player player, Entity target) {
        this.player = player;
        this.target = target;
    }

    public Player getPlayer() {
        return player;
    }

    public Entity getTarget() {
        return target;
    }
}
