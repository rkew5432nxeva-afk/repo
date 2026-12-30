package com.unbreakable.miner.config;

public class ModConfig {
    public boolean enabled = false;
    public boolean autoDefense = true;
    public boolean backfillEnabled = true;
    public boolean autoEat = true;
    public boolean autoMend = true;

    // Hunger threshold (0-20). Triggers eating at or below this value.
    public int hungerThreshold = 14;

    // Durability fraction (0.0 - 1.0) at which auto-mend triggers / stops.
    public double mendStartThreshold = 0.25;
    public double mendStopThreshold = 0.90;

    // Max scan radius (in blocks) for spawners or target blocks.
    public int scanRadius = 32;

    // Optional target mob entity id for spawners, e.g. "minecraft:skeleton".
    public String targetSpawnerEntity = "";

    // Optional target block id for normal mining, e.g. "minecraft:diamond_ore".
    public String targetBlockId = "";
}
