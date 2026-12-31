package dev.spawnerhunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

/** Everything that reads or rearranges the inventory. Slots 0-8 are the hotbar, 9-35 the backpack. */
final class Gear {
    private static final int MAIN_SIZE = 36;

    private final HunterConfig config;

    Gear(HunterConfig config) {
        this.config = config;
    }

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    static boolean isTool(ItemStack stack) {
        return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES)
                || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.SWORDS);
    }

    static int usesLeft(ItemStack stack) {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    static double durability(ItemStack stack) {
        return stack.getMaxDamage() <= 0 ? 1.0 : (double) usesLeft(stack) / stack.getMaxDamage();
    }

    boolean usable(ItemStack stack) {
        return !stack.isEmpty() && (stack.getMaxDamage() <= 0 || usesLeft(stack) > config.durabilityReserve);
    }

    static boolean hasMending(ItemStack stack) {
        for (Holder<Enchantment> enchantment : stack.getEnchantments().keySet()) {
            if (enchantment.is(Enchantments.MENDING)) {
                return true;
            }
        }
        return false;
    }

    /** Selects the right tool for a block: sword for cobwebs, otherwise the fastest pickaxe, axe or shovel. */
    boolean equipFor(BlockState state) {
        if (state.is(Blocks.COBWEB)) {
            return equipSword();
        }
        int best = -1;
        float bestSpeed = 1.0f; // bare hands
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = player().getInventory().getItem(i);
            boolean digger = stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS);
            if (!digger || !usable(stack)) {
                continue;
            }
            float speed = stack.getDestroySpeed(state);
            if (speed > bestSpeed) {
                best = i;
                bestSpeed = speed;
            }
        }
        if (best >= 0) {
            return select(best);
        }
        avoidWearingOutHeldTool();
        return false;
    }

    boolean equipSword() {
        int best = -1;
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = player().getInventory().getItem(i);
            // Swords have no simple damage getter; more max durability means a better material (gold aside).
            if (stack.is(ItemTags.SWORDS) && usable(stack)
                    && (best < 0 || stack.getMaxDamage() > player().getInventory().getItem(best).getMaxDamage())) {
                best = i;
            }
        }
        if (best >= 0) {
            return select(best);
        }
        avoidWearingOutHeldTool();
        return false;
    }

    /** If the held tool is nearly broken and there is no replacement, hold something else. */
    private void avoidWearingOutHeldTool() {
        ItemStack held = player().getInventory().getItem(player().getInventory().getSelectedSlot());
        if (held.isEmpty() || !isTool(held) || usable(held)) {
            return;
        }
        for (int i = 0; i < 9; i++) {
            if (!isTool(player().getInventory().getItem(i))) {
                player().getInventory().setSelectedSlot(i);
                return;
            }
        }
    }

    boolean has(Predicate<ItemStack> test) {
        return find(test) >= 0;
    }

    int find(Predicate<ItemStack> test) {
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = player().getInventory().getItem(i);
            if (!stack.isEmpty() && test.test(stack)) {
                return i;
            }
        }
        return -1;
    }

    int bestFood() {
        int best = -1;
        int bestNutrition = 0;
        for (int i = 0; i < MAIN_SIZE; i++) {
            ItemStack stack = player().getInventory().getItem(i);
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null || stack.get(DataComponents.CONSUMABLE) == null) {
                continue;
            }
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if (!config.neverEat.contains(id) && food.nutrition() > bestNutrition) {
                best = i;
                bestNutrition = food.nutrition();
            }
        }
        return best;
    }

    /** Puts inventory slot {@code slot} in the player's hand, moving it to the hotbar first if needed. */
    boolean select(int slot) {
        LocalPlayer player = player();
        if (slot < 0) {
            return false;
        }
        if (slot >= 9) {
            // Only touch the inventory when no chest or other screen is open.
            if (player.containerMenu != player.inventoryMenu) {
                return false;
            }
            int target = freeHotbarSlot();
            // In the inventory menu, backpack slots 9-35 keep the same numbers. SWAP's button is the hotbar slot.
            Minecraft.getInstance().gameMode.handleContainerInput(
                    player.inventoryMenu.containerId, slot, target, ContainerInput.SWAP, player);
            slot = target;
        }
        player.getInventory().setSelectedSlot(slot);
        return true;
    }

    private int freeHotbarSlot() {
        for (int i = 0; i < 9; i++) {
            if (player().getInventory().getItem(i).isEmpty()) {
                return i;
            }
        }
        for (int i = 8; i >= 0; i--) {
            ItemStack stack = player().getInventory().getItem(i);
            if (!isTool(stack) && stack.get(DataComponents.FOOD) == null) {
                return i;
            }
        }
        return player().getInventory().getSelectedSlot();
    }
}
