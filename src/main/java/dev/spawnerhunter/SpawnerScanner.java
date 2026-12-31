package dev.spawnerhunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;

/** Finds mob spawners in the chunks the client already has loaded. */
final class SpawnerScanner {
    record Spawner(BlockPos pos, String mob) {
    }

    private SpawnerScanner() {
    }

    static List<Spawner> scan(BlockPos center, int radius) {
        List<Spawner> found = new ArrayList<>();
        ClientLevel level = Minecraft.getInstance().level;
        long limit = (long) radius * radius;
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                if (!(level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof SpawnerBlockEntity spawner && entity.getBlockPos().distSqr(center) <= limit) {
                        found.add(new Spawner(spawner.getBlockPos().immutable(), mobOf(level, spawner)));
                    }
                }
            }
        }
        return found;
    }

    /** The mob at a loaded position, or "" if there is no readable spawner there. */
    static String mobAt(BlockPos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        return level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner ? mobOf(level, spawner) : "";
    }

    /** The id of the mob a spawner produces, or "" if the server has not sent it. */
    private static String mobOf(ClientLevel level, SpawnerBlockEntity spawner) {
        CompoundTag tag = spawner.getUpdateTag(level.registryAccess());
        return tag.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getStringOr("id", "");
    }
}
