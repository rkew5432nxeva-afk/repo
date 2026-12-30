package com.unbreakable.miner.process;

import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ProcessManager {
    private final List<BotProcess> processes = new ArrayList<>();
    private BotProcess currentActive = null;

    public void register(BotProcess process) {
        processes.add(process);
        processes.sort(Comparator.comparingDouble(BotProcess::priority).reversed());
    }

    public void tick(Minecraft mc) {
        BotProcess winner = null;
        for (BotProcess p : processes) {
            if (p.isActive(mc)) {
                winner = p;
                break;
            }
        }

        if (currentActive != winner) {
            if (currentActive != null) {
                currentActive.onLostControl(mc);
            }
            currentActive = winner;
        }

        if (currentActive != null) {
            currentActive.onTick(mc);
        }
    }

    public void deactivateAll(Minecraft mc) {
        if (currentActive != null) {
            currentActive.onLostControl(mc);
            currentActive = null;
        }
    }

    public BotProcess getCurrentActive() {
        return currentActive;
    }
}
