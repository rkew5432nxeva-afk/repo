package dev.spawnerhunter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** User settings, stored in config/spawnerhunter.json. Edit the file while the game is closed. */
public final class HunterConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Entity ids of the spawners to mine. */
    public List<String> targets = new ArrayList<>(List.of("minecraft:skeleton", "minecraft:zombie"));
    /** Spawners farther than this from where you typed "start" are ignored. */
    public int radius = 64;

    /** Default distance limit for a hunt, measured from where you start. */
    public int globalRange = 2000;
    /** Draw the target, path and mined-block overlays. */
    public boolean overlay = true;

    /** Eat when the food bar is at or below this (20 = full). */
    public int eatAtFood = 14;
    public List<String> neverEat = new ArrayList<>(List.of(
            "minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:poisonous_potato",
            "minecraft:pufferfish", "minecraft:chorus_fruit", "minecraft:chicken",
            "minecraft:suspicious_stew", "minecraft:enchanted_golden_apple"));

    /** Start a repair when a Mending tool has this fraction of durability left, stop at the second value. */
    public double repairBelow = 0.25;
    public double repairUntil = 0.90;
    /** Tools with this many uses or fewer left are never used, so they don't break. */
    public int durabilityReserve = 10;

    /** At or below this health (20 = full) stop mining and only defend and eat. */
    public float minHealth = 8.0f;
    /** Walk up to hostiles within this many blocks. Closer ones in reach are just hit. */
    public double defendRadius = 6.0;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("spawnerhunter.json");
    }

    public static HunterConfig load() {
        try {
            if (Files.exists(path())) {
                HunterConfig config = GSON.fromJson(Files.readString(path()), HunterConfig.class);
                if (config != null) {
                    return config;
                }
            }
        } catch (IOException | RuntimeException e) {
            // A broken file must not crash the game; keep it for the user to fix and use defaults.
            System.err.println("[SpawnerHunter] Could not read config: " + e);
            return new HunterConfig();
        }
        HunterConfig config = new HunterConfig();
        config.save();
        return config;
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("[SpawnerHunter] Could not save config: " + e);
        }
    }
}
