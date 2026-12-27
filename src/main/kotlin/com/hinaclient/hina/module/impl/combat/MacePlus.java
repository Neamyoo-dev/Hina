package com.hinaclient.hina.module.impl.combat;

import com.hinaclient.hina.event.EventListener;
import com.hinaclient.hina.event.impl.AttackEvent;
import com.hinaclient.hina.event.impl.ClientTickEvent;
import com.hinaclient.hina.event.impl.PostAttackEvent;
import com.hinaclient.hina.mixin.mixins.accessors.MinecraftAccessor;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.setting.BooleanSetting;
import com.hinaclient.hina.utils.chat.ChatUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.EntityHitResult;

import java.util.concurrent.ThreadLocalRandom;

public class MacePlus extends Module {
    private static final int MIN_SWITCH_DELAY_TICKS = 1;
    private static final int MAX_SWITCH_DELAY_TICKS = 3;

    private final BooleanSetting blockingDebug = new BooleanSetting("BlockingDebug", false);

    private int originalSlot = -1;
    private int expectedSlot = -1;
    private LocalPlayer slotOwner;
    private int switchTicksRemaining;

    private LivingEntity shieldTarget;
    private boolean issuingFollowUp;

    public MacePlus() {
        super("MacePlus", Category.HACKS);
        addSetting(blockingDebug);
    }

    @EventListener
    private void onAttack(AttackEvent event) {
        if (client.player == null || client.level == null || issuingFollowUp) return;
        if (event.getPlayer() != client.player) return;
        LivingEntity target = event.getTarget();
        if (target == null || !target.isAlive() || target.level() != client.level) return;

        if (slotOwner != null && !ownsSelectedSlot()) resetState(false);

        if (shieldTarget != null) {
            if (target == shieldTarget) {
                event.setCancelled(true);
                return;
            }
            resetState(true);
        }

        boolean blocking = target.isBlocking();
        debugBlocking(target, "attack");
        int maceSlot = findBestMaceSlot(blocking || MaceItem.canSmashAttack(client.player));
        if (maceSlot == -1) return;

        if (blocking) {
            int axeSlot = findAxeSlot();
            if (axeSlot == -1) return;

            selectSlot(axeSlot);
            shieldTarget = target;
            switchTicksRemaining = 0;
            // The original click hits with the axe. Vanilla syncs the slot before attacking.
        } else {
            if (slotOwner == null && client.player.getInventory().getSelectedSlot() == maceSlot) return;
            selectSlot(maceSlot);
            scheduleSlotChange();
        }
    }

    @EventListener
    private void afterAttack(PostAttackEvent event) {
        if (shieldTarget != null && event.getTarget() == shieldTarget
                && event.getPlayer() == slotOwner && ownsSelectedSlot()) {
            scheduleSlotChange();
        }
    }

    @EventListener
    private void onTick(ClientTickEvent event) {
        if (slotOwner == null) return;
        if (!ownsSelectedSlot() || client.level == null) {
            resetState(false);
            return;
        }

        if (switchTicksRemaining == 0 || (shieldTarget != null && !canFollowUp())) {
            resetState(true);
            return;
        }
        if (--switchTicksRemaining > 0) return;

        if (shieldTarget == null) {
            resetState(true);
            return;
        }

        int maceSlot = findBestMaceSlot(true);
        if (maceSlot == -1) {
            resetState(true);
            return;
        }
        // The remote blocking flag may still reflect the state before the axe hit.
        debugBlocking(shieldTarget, "axe-to-mace follow-up");
        shieldTarget = null;
        selectSlot(maceSlot);
        issuingFollowUp = true;
        try {
            ((MinecraftAccessor) client).miohr$startAttack();
        } finally {
            issuingFollowUp = false;
            scheduleSlotChange();
        }
    }

    private boolean canFollowUp() {
        return shieldTarget.isAlive() && !shieldTarget.isRemoved()
                && shieldTarget.level() == client.level
                && client.player.isAlive() && !client.player.isSpectator()
                && !client.player.isUsingItem() && !client.player.isHandsBusy()
                && client.gameMode != null && client.screen == null && client.getOverlay() == null
                && !client.isPaused() && client.isWindowActive()
                && client.hitResult instanceof EntityHitResult hit && hit.getEntity() == shieldTarget
                && client.player.isWithinAttackRange(shieldTarget.getBoundingBox(), 0.0)
                && client.player.getInventory().getItem(expectedSlot).getItem() instanceof AxeItem;
    }

    private boolean ownsSelectedSlot() {
        return slotOwner != null && slotOwner == client.player
                && slotOwner.getInventory().getSelectedSlot() == expectedSlot;
    }

    private void selectSlot(int slot) {
        if (slotOwner == null) {
            slotOwner = client.player;
            originalSlot = slotOwner.getInventory().getSelectedSlot();
        }
        client.player.getInventory().setSelectedSlot(slot);
        expectedSlot = slot;
    }

    private void scheduleSlotChange() {
        switchTicksRemaining = ThreadLocalRandom.current().nextInt(MIN_SWITCH_DELAY_TICKS, MAX_SWITCH_DELAY_TICKS + 1);
    }

    private void resetState(boolean restoreSlot) {
        if (restoreSlot && ownsSelectedSlot()) {
            slotOwner.getInventory().setSelectedSlot(originalSlot);
        }
        shieldTarget = null;
        switchTicksRemaining = 0;
        originalSlot = -1;
        expectedSlot = -1;
        slotOwner = null;
    }

    private void debugBlocking(LivingEntity entity, String reason) {
        if (!blockingDebug.getValue()) return;
        ItemStack activeItem = entity.getItemInHand(entity.getUsedItemHand());
        BlocksAttacks blocksAttacks = activeItem.get(DataComponents.BLOCKS_ATTACKS);
        ChatUtils.addChatMessage("MacePlus: " + reason + " | target=" + entity.getId()
                + " using=" + entity.isUsingItem() + " hand=" + entity.getUsedItemHand()
                + " item=" + BuiltInRegistries.ITEM.getKey(activeItem.getItem())
                + " useTicks=" + entity.getTicksUsingItem()
                + " blockDelay=" + (blocksAttacks == null ? "none" : blocksAttacks.blockDelayTicks())
                + " blocking=" + entity.isBlocking());
    }

    private int findAxeSlot() {
        for (int i = 0; i <= 8; i++) {
            ItemStack stack = client.player.getInventory().getItem(i);
            if (stack.getItem() instanceof AxeItem) return i;
        }
        return -1;
    }

    private int findBestMaceSlot(boolean preferDensity) {
        ResourceKey<Enchantment> preferred = preferDensity ? Enchantments.DENSITY : Enchantments.BREACH;
        int fallback = -1, best = -1;
        for (int i = 0; i <= 8; i++) {
            ItemStack stack = client.player.getInventory().getItem(i);
            if (!stack.is(Items.MACE)) continue;
            fallback = i;
            if (hasEnchant(stack, preferred)) best = i;
        }
        return best != -1 ? best : fallback;
    }

    private boolean hasEnchant(ItemStack stack, ResourceKey<Enchantment> key) {
        if (stack.isEmpty()) return false;
        Holder<Enchantment> holder = getEnchantmentsHolder(key);
        if (holder == null) return false;
        return EnchantmentHelper.getItemEnchantmentLevel(holder, stack) > 0;
    }

    private Holder<Enchantment> getEnchantmentsHolder(ResourceKey<Enchantment> key) {
        if (client.level == null) return null;
        var registry = client.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return registry.get(key).orElse(null);
    }

    @Override
    protected void onDisable() {
        resetState(true);
        super.onDisable();
    }
}
