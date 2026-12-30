package com.unbreakable.miner.process;

import net.minecraft.client.Minecraft;

/**
 * Modeled after Baritone's IBaritoneProcess architecture.
 * Higher priority processes automatically pause lower priority ones.
 */
public interface BotProcess {
    double priority();

    boolean isActive(Minecraft mc);

    void onTick(Minecraft mc);

    default void onLostControl(Minecraft mc) {
    }

    String displayName();
}
