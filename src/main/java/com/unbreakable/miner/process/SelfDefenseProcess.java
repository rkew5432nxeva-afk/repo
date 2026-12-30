package com.unbreakable.miner.process;

import com.unbreakable.miner.config.ModConfig;
import com.unbreakable.miner.util.InventoryHelper;
import com.unbreakable.miner.util.LookHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Priority 2: Reactive self-defense.
 * Only activates after a mob attacks the player first (getLastHurtByMob).
 * After the attacker dies, seals the space behind the player with a solid block.
 */
public class SelfDefenseProcess implements BotProcess {
    private final ModConfig config;
    private LivingEntity activeTarget = null;
    private boolean sealBehindAfterKill = false;

    public SelfDefenseProcess(ModConfig config) {
        this.config = config;
    }

    @Override
    public double priority() {
        return 80.0;
    }

    @Override
    public boolean isActive(Minecraft mc) {
        if (!config.autoDefense || mc.player == null) return false;

        if (sealBehindAfterKill) {
            return true;
        }

        LivingEntity attacker = mc.player.getLastHurtByMob();
        if (attacker != null && attacker.isAlive() && attacker.distanceTo(mc.player) <= 6.5) {
            activeTarget = attacker;
            return true;
        }

        if (activeTarget != null && !activeTarget.isAlive()) {
            activeTarget = null;
            sealBehindAfterKill = config.backfillEnabled;
            return sealBehindAfterKill;
        }

        activeTarget = null;
        return false;
    }

    @Override
    public void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null) return;

        if (sealBehindAfterKill) {
            placeBlockBehind(mc, player);
            sealBehindAfterKill = false;
            return;
        }

        if (activeTarget == null || !activeTarget.isAlive()) return;

        int swordSlot = InventoryHelper.findSwordSlot(player.getInventory());
        if (swordSlot != -1) {
            player.getInventory().setSelectedSlot(swordSlot);
        }

        LookHelper.lookAt(player, activeTarget.getEyePosition());

        if (player.getAttackStrengthScale(0.0f) >= 0.95f && player.distanceTo(activeTarget) <= 3.6) {
            mc.gameMode.attack(player, activeTarget);
          player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
        }
    }

    private void placeBlockBehind(Minecraft mc, LocalPlayer player) {
        int blockSlot = InventoryHelper.findSolidBlockSlot(player.getInventory());
        if (blockSlot == -1 || mc.level == null || mc.gameMode == null) return;

        Direction backDir = player.getDirection().getOpposite();
        BlockPos behindFeet = player.blockPosition().relative(backDir);
        if (!mc.level.getBlockState(behindFeet).canBeReplaced()) return;

        player.getInventory().setSelectedSlot(blockSlot);
        Vec3 hitVec = Vec3.atCenterOf(behindFeet);
        LookHelper.lookAt(player, hitVec);
        BlockHitResult hit = new BlockHitResult(hitVec, Direction.UP, behindFeet.below(), false);
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
    }

    @Override
    public String displayName() {
        return "SelfDefense";
    }
}
