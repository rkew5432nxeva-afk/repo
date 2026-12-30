# Unbreakable Spawner Miner (Fabric 26.3 Source Skeleton)

Standalone Fabric client mod modeled after Baritone's `IBaritoneProcess` priority architecture — without modifying Baritone itself.

## Included Features
- **Specific Spawner Mining**: `/usm spawner skeleton` or `/usm spawner spider`
- **Specific Block Mining**: `/usm mine diamond_ore`
- **Reactive Self-Defense**: Only activates when a mob hits you first (`getLastHurtByMob()`), switches to sword, fights back, and seals the space behind you after the kill.
- **Backfill**: `/usm backfill on|off` seals tunnel blocks behind you as you move.
- **Auto-Eat**: Eats food from hotbar when hunger drops below threshold (`hungerThreshold = 14`).
- **Auto-Mend**: Aims downward and throws `Items.EXPERIENCE_BOTTLE` when any tool drops below `25%` durability until it reaches `90%`.

> Note: Does **not** include server anti-cheat bypass or evasion logic.

## Build Instructions
1. Extract this folder and open a terminal inside it.
2. Ensure **Java 25** and **Gradle** (or Fabric Loom template wrapper) are installed.
3. Verify the exact `26.3` Fabric API version and `BaseSpawner` entity getter in your Loom workspace (`SpawnerMineProcess.java` marks that line clearly).
4. Run:
   ```bash
   gradle build
   ```
5. Find the compiled mod `.jar` in `build/libs/`.
