package com.unbreakable.miner.process;

import com.unbreakable.miner.config.ModConfig;
import com.unbreakable.miner.util.InventoryHelper;
import com.unbreakable.miner.util.LookHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Priority 4: Mines ONLY a specific mob spawner (by entity id) or a specific block id.
 * Unlike default Baritone #mine spawner (which mines every spawner type),
 * this checks SpawnerBlockEntity data before selecting a target.
 */
public class SpawnerMineProcess implements BotProcess {
    private final ModConfig config;
    private BlockPos targetPos = null;

    public SpawnerMineProcess(ModConfig config) {
        this.config = config;
    }

    @Override
    public double priority() {
        return 10.0;
    }

    @Override
    public boolean isActive(Minecraft mc) {
        if (mc.player == null || mc.level == null) return false;
        boolean hasSpawnerTarget = !config.targetSpawnerEntity.isEmpty();
        boolean hasBlockTarget = !config.targetBlockId.isEmpty();
        return hasSpawnerTarget || hasBlockTarget;
    }

    @Override
    public void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) return;

        if (targetPos == null || !matchesTarget(mc, targetPos)) {
            targetPos = findNearestTarget(mc, player.blockPosition());
            if (targetPos == null) return;
        }

        Vec3 center = Vec3.atCenterOf(targetPos);
        LookHelper.lookAt(player, center);

        double dist = player.getEyePosition().distanceTo(center);
        if (dist > 4.2) {
            // Walk straight toward target (plug in full A* pathing here if desired)
            mc.options.keyUp.setDown(true);
            return;
        }

        mc.options.keyUp.setDown(false);
        BlockState state = mc.level.getBlockState(targetPos);
        int toolSlot = InventoryHelper.findHotbarSlotForBlock(player.getInventory(), state);
        player.getInventory().setSelectedSlot(toolSlot);

        mc.gameMode.continueDestroyBlock(targetPos, Direction.UP);
       player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
    }

    private BlockPos findNearestTarget(Minecraft mc, BlockPos origin) {
        int r = config.scanRadius;
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r / 2; dy <= r / 2; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (matchesTarget(mc, cursor)) {
                        double d = origin.distSqr(cursor);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = cursor.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    private boolean matchesTarget(Minecraft mc, BlockPos pos) {
        if (mc.level == null) return false;
        BlockState state = mc.level.getBlockState(pos);

        // Specific spawner check
        if (!config.targetSpawnerEntity.isEmpty()) {
            if (!state.is(Blocks.SPAWNER)) return false;
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof SpawnerBlockEntity spawnerBe) {
                // Checks entity id string from the spawner's entity data
                String spawnerData = spawnerBe.getSpawner().toString();
                // Replace with exact 26.3 BaseSpawner entity getter/save tag check when compiling in Loom
                return spawnerData.contains(config.targetSpawnerEntity);
            }
            return false;
        }

        // Specific block/item mining check
        if (!config.targetBlockId.isEmpty()) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            return id != null && id.toString().equals(config.targetBlockId);
        }

        return false;
    }

    @Override
    public void onLostControl(Minecraft mc) {
        if (mc.options != null) {
            mc.options.keyUp.setDown(false);
        }
    }

    @Override
    public String displayName() {
        return "SpawnerMine";
    }
}
