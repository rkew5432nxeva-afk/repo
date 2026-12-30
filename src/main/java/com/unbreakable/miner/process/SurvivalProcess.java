package com.unbreakable.miner.process;

import com.unbreakable.miner.config.ModConfig;
import com.unbreakable.miner.util.InventoryHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

/**
 * Priority 1: Auto-Eat when hunger is low & Auto-Mend tools with XP bottles.
 */
public class SurvivalProcess implements BotProcess {
    private final ModConfig config;
    private boolean eating = false;
    private boolean mending = false;

    public SurvivalProcess(ModConfig config) {
        this.config = config;
    }

    @Override
    public double priority() {
        return 100.0;
    }

    @Override
    public boolean isActive(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) return false;

        if (config.autoEat) {
            int foodLevel = player.getFoodData().getFoodLevel();
            if (foodLevel <= config.hungerThreshold && InventoryHelper.findFoodSlot(player.getInventory()) != -1) {
                eating = true;
                mending = false;
                return true;
            }
            if (eating && foodLevel < 20 && InventoryHelper.findFoodSlot(player.getInventory()) != -1) {
                return true;
            }
            eating = false;
        }

        if (config.autoMend && InventoryHelper.findXpBottleSlot(player.getInventory()) != -1) {
            double threshold = mending ? config.mendStopThreshold : config.mendStartThreshold;
            if (InventoryHelper.needsMending(player, threshold)) {
                mending = true;
                return true;
            }
            mending = false;
        }

        return false;
    }

    @Override
    public void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null) return;

        if (eating) {
            int foodSlot = InventoryHelper.findFoodSlot(player.getInventory());
            if (foodSlot != -1) {
                player.getInventory().setSelectedSlot(foodSlot);
                mc.options.keyUse.setDown(true);
            }
            return;
        }

        if (mending) {
            mc.options.keyUse.setDown(false);
            int xpSlot = InventoryHelper.findXpBottleSlot(player.getInventory());
            if (xpSlot != -1) {
                player.getInventory().setSelectedSlot(xpSlot);
                // Aim straight down so XP orbs land directly on the player
                player.setXRot(90.0f);
                mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            }
        }
    }

    @Override
    public void onLostControl(Minecraft mc) {
        eating = false;
        mending = false;
        if (mc.options != null) {
            mc.options.keyUse.setDown(false);
        }
    }

    @Override
    public String displayName() {
        return "Survival (Auto-Eat / Auto-Mend)";
    }
}
