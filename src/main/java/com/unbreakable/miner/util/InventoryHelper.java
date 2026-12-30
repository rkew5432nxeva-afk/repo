package com.unbreakable.miner.util;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

public final class InventoryHelper {
    private InventoryHelper() {}

    public static int findHotbarSlotForBlock(Inventory inv, BlockState state) {
        int bestSlot = inv.getSelectedSlot();
        float bestSpeed = 1.0f;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            float speed = stack.getDestroySpeed(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    public static int findSwordSlot(Inventory inv) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(Items.NETHERITE_SWORD)
                    || stack.is(Items.DIAMOND_SWORD)
                    || stack.is(Items.IRON_SWORD)
                    || stack.is(Items.STONE_SWORD)
                    || stack.is(Items.GOLDEN_SWORD)
                    || stack.is(Items.WOODEN_SWORD)) {
                return i;
            }
        }
        return -1;
    }

    public static int findFoodSlot(Inventory inv) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.has(DataComponents.FOOD)) {
                return i;
            }
        }
        return -1;
    }

    public static int findXpBottleSlot(Inventory inv) {
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).is(Items.EXPERIENCE_BOTTLE)) {
                return i;
            }
        }
        return -1;
    }

    public static int findSolidBlockSlot(Inventory inv) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() instanceof BlockItem blockItem) {
                if (blockItem.getBlock().defaultBlockState().isSolid()) {
                    return i;
                }
            }
        }
        return -1;
    }

    public static double getDurabilityFraction(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
            return 1.0;
        }
        return (double) (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
    }

    public static boolean needsMending(LocalPlayer player, double startThreshold) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.isDamageableItem() && getDurabilityFraction(s) < startThreshold) {
                return true;
            }
        }
        return player.getItemBySlot(EquipmentSlot.OFFHAND).isDamageableItem()
                && getDurabilityFraction(player.getItemBySlot(EquipmentSlot.OFFHAND)) < startThreshold;
    }
}
