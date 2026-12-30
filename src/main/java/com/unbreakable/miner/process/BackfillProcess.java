package com.unbreakable.miner.process;

import com.unbreakable.miner.config.ModConfig;
import com.unbreakable.miner.util.InventoryHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Priority 3: Periodically seals the tunnel behind the player as they advance.
 * Inspired by Baritone's BackfillProcess.
 */
public class BackfillProcess implements BotProcess {
    private final ModConfig config;
    private BlockPos lastPos = null;
    private BlockPos pendingSealPos = null;

    public BackfillProcess(ModConfig config) {
        this.config = config;
    }

    @Override
    public double priority() {
        return 40.0;
    }

    @Override
    public boolean isActive(Minecraft mc) {
        if (!config.backfillEnabled || mc.player == null || mc.level == null) return false;

        BlockPos current = mc.player.blockPosition();
        if (lastPos != null && !current.equals(lastPos) && current.distManhattan(lastPos) == 1) {
            if (mc.level.getBlockState(lastPos).canBeReplaced()
                    && InventoryHelper.findSolidBlockSlot(mc.player.getInventory()) != -1) {
                pendingSealPos = lastPos;
                lastPos = current;
                return true;
            }
        }
        lastPos = current;
        return pendingSealPos != null;
    }

    @Override
    public void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || mc.level == null || pendingSealPos == null) return;

        int blockSlot = InventoryHelper.findSolidBlockSlot(player.getInventory());
        if (blockSlot != -1 && mc.level.getBlockState(pendingSealPos).canBeReplaced()) {
            player.getInventory().setSelectedSlot(blockSlot);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pendingSealPos), Direction.UP, pendingSealPos.below(), false);
            mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        }
        pendingSealPos = null;
    }

    @Override
    public String displayName() {
        return "Backfill";
    }
}
