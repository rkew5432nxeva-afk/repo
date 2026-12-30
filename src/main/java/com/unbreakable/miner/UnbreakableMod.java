package com.unbreakable.miner;

import com.unbreakable.miner.command.ChatPrefixCommands;
import com.unbreakable.miner.command.ModCommands;
import com.unbreakable.miner.config.ModConfig;
import com.unbreakable.miner.process.BackfillProcess;
import com.unbreakable.miner.process.ProcessManager;
import com.unbreakable.miner.process.SelfDefenseProcess;
import com.unbreakable.miner.process.SpawnerMineProcess;
import com.unbreakable.miner.process.SurvivalProcess;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

public class UnbreakableMod implements ClientModInitializer {
    public static final ModConfig CONFIG = new ModConfig();
    public static final ProcessManager PROCESSES = new ProcessManager();

    public static SurvivalProcess SURVIVAL;
    public static SelfDefenseProcess DEFENSE;
    public static BackfillProcess BACKFILL;
    public static SpawnerMineProcess MINER;

    @Override
    public void onInitializeClient() {
        SURVIVAL = new SurvivalProcess(CONFIG);
        DEFENSE = new SelfDefenseProcess(CONFIG);
        BACKFILL = new BackfillProcess(CONFIG);
        MINER = new SpawnerMineProcess(CONFIG);

        // Process priority mirrors Baritone's IBaritoneProcess model:
        // Survival (eat/mend) > SelfDefense > Backfill > SpawnerMine
        PROCESSES.register(SURVIVAL);
        PROCESSES.register(DEFENSE);
        PROCESSES.register(BACKFILL);
        PROCESSES.register(MINER);

        ModCommands.register(CONFIG);
        ChatPrefixCommands.register(CONFIG);

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!CONFIG.enabled) {
            PROCESSES.deactivateAll(mc);
            return;
        }
        PROCESSES.tick(mc);
    }
}
