package dev.spawnerhunter;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.cache.IWorldData;
import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalGetToBlock;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.pathing.goals.GoalXZ;
import baritone.api.process.IBaritoneProcess;
import baritone.api.process.PathingCommand;
import baritone.api.process.PathingCommandType;
import baritone.api.utils.Helper;
import baritone.api.utils.Rotation;
import baritone.api.utils.RotationUtils;
import baritone.api.utils.input.Input;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The whole bot, as one Baritone process. Baritone calls {@link #onTick} once per tick while we are active,
 * and we answer with either "walk to this goal" or "stand still". Jobs are checked in priority order:
 * defend, eat, repair, mine.
 */
final class HunterProcess implements IBaritoneProcess {
    private static final double ATTACK_REACH = 3.0;
    private static final double MINE_REACH = 4.5;
    private static final int GIVE_UP_TICKS = 20 * 90;
    private static final int STUCK_IN_GOAL_TICKS = 100;
    private static final int LOADED_SCAN = 192;
    private static final int MAX_DUG_SHOWN = 500;
    private static final Set<String> NEUTRAL_UNTIL_ANGRY =
            Set.of("minecraft:enderman", "minecraft:zombified_piglin", "minecraft:piglin");

    private final IBaritone baritone;
    private final HunterConfig config;
    private final Gear gear;

    private boolean running;
    private BlockPos anchor;
    private BlockPos target;
    private final Set<BlockPos> skipped = new HashSet<>();
    private int mined;
    private int ticks;
    private boolean global;
    private int range;
    private ClientLevel world;
    private List<BlockPos> cache;
    private int cacheTick;
    private boolean confirmed;
    private boolean attacked;
    private double bestDistance;
    private int noProgressTicks;

    // Overlay data
    private final Set<BlockPos> minedSpawners = new LinkedHashSet<>();
    private final LinkedHashSet<BlockPos> dugBlocks = new LinkedHashSet<>();
    private List<SpawnerScanner.Spawner> visibleTargets = List.of();
    private BlockPos diggingAt;
    private int stuckTicks;

    private int eatingTicks = -1;

    private int repairSlot = -1;
    private int repairTicks;
    private int bottlesThrown;
    private boolean repairGaveUp;

    private Runnable restoreSettings = () -> { };
    private boolean baritonePathWasShown;

    HunterProcess(IBaritone baritone, HunterConfig config) {
        this.baritone = baritone;
        this.config = config;
        this.gear = new Gear(config);
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static void log(String message) {
        Helper.HELPER.logDirect("[SpawnerHunter] " + message);
    }

    // ---- start / stop ------------------------------------------------------------------------------------------

    void start(int distance, boolean globalMode) {
        if (running) {
            log("Already running.");
            return;
        }
        LocalPlayer player = mc().player;
        baritone.getPathingBehavior().cancelEverything();
        anchor = player.blockPosition().immutable();
        range = distance;
        global = globalMode;
        world = mc().level;
        skipped.clear();
        cache = null;
        ticks = 0;
        int found = candidates(anchor).size();
        if (found == 0) {
            List<String> seen = SpawnerScanner.scan(anchor, global ? LOADED_SCAN : range).stream()
                    .map(SpawnerScanner.Spawner::mob).toList();
            log("No candidate spawner within " + range + " blocks. Loaded spawners: "
                    + (seen.isEmpty() ? "none" : seen)
                    + (global ? ". Nothing useful in Baritone's cache either: it only knows places you have been." : ""));
            return;
        }
        if (!hasPickaxe()) {
            log("You need a pickaxe with more than " + config.durabilityReserve + " uses left.");
            return;
        }
        applySettings();
        target = null;
        mined = 0;
        minedSpawners.clear();
        dugBlocks.clear();
        diggingAt = null;
        visibleTargets = List.of();
        eatingTicks = -1;
        repairSlot = -1;
        repairGaveUp = false;
        running = true;
        log((global ? "Global hunt: " : "Hunting ") + found + " candidate spawner(s) within " + range + " blocks.");
    }

    private boolean hasPickaxe() {
        return gear.has(s -> s.is(ItemTags.PICKAXES) && gear.usable(s));
    }

    /** For commands only. Never call from onTick: cancelEverything() there corrupts Baritone's process list. */
    void stop(String reason) {
        if (!running) {
            return;
        }
        shutDown(reason);
        baritone.getPathingBehavior().cancelEverything();
    }

    private void shutDown(String reason) {
        running = false;
        releaseKeys();
        restoreSettings.run();
        log(reason + " Mined " + mined + " spawner(s).");
    }

    /** Changes the few Baritone settings we depend on and remembers how to put them back. */
    private void applySettings() {
        Settings settings = BaritoneAPI.getSettings();
        boolean oldAssume = settings.assumeExternalAutoTool.value;
        boolean oldFreeLook = settings.freeLook.value;
        boolean oldDisconnect = settings.disconnectOnArrival.value;
        boolean oldRenderPath = settings.renderPath.value;
        List<Block> oldDisallow = settings.blocksToDisallowBreaking.value;

        // We pick tools ourselves; Baritone still plans as if the best one will be used.
        settings.assumeExternalAutoTool.value = true;
        settings.freeLook.value = false;
        settings.disconnectOnArrival.value = false;
        // Baritone must never dig through a spawner on the way. Only our own mining code breaks the target.
        List<Block> disallow = new ArrayList<>(oldDisallow);
        disallow.add(Blocks.SPAWNER);
        settings.blocksToDisallowBreaking.value = disallow;

        restoreSettings = () -> {
            settings.assumeExternalAutoTool.value = oldAssume;
            settings.freeLook.value = oldFreeLook;
            settings.disconnectOnArrival.value = oldDisconnect;
            settings.blocksToDisallowBreaking.value = oldDisallow;
            settings.renderPath.value = oldRenderPath;
        };
        baritonePathWasShown = oldRenderPath;
    }

    String status() {
        if (!running) {
            return "Idle. Targets: " + config.targets;
        }
        return "Running (" + (global ? "global" : "local") + ", " + range + " blocks). Mined " + mined + ", current target "
                + (target == null ? "none" : target.toShortString()) + ". Targets: " + config.targets;
    }

    // ---- IBaritoneProcess --------------------------------------------------------------------------------------

    @Override
    public boolean isActive() {
        return running;
    }

    @Override
    public boolean isTemporary() {
        return false;
    }

    @Override
    public double priority() {
        return 5; // above Baritone's own processes
    }

    @Override
    public void onLostControl() {
        // "#stop", leaving the world, etc.
        if (running) {
            shutDown("Stopped.");
        }
        // "#stop" also clears what the overlay left behind, even after a hunt has ended by itself.
        minedSpawners.clear();
        dugBlocks.clear();
        diggingAt = null;
    }

    @Override
    public String displayName0() {
        return "Spawner Hunter";
    }

    @Override
    public PathingCommand onTick(boolean calcFailed, boolean isSafeToCancel) {
        LocalPlayer player = mc().player;
        ticks++;
        if (player.isDeadOrDying()) {
            return finish("You died, stopping.");
        }
        if (mc().level != world) {
            return finish("The world or dimension changed, stopping.");
        }
        // Our overlay draws the path, so hide Baritone's copy while it is on.
        BaritoneAPI.getSettings().renderPath.value = !config.overlay && baritonePathWasShown;
        recordDugBlock();
        if (config.overlay && ticks % 20 == 1) {
            visibleTargets = candidates(player.blockPosition()).stream()
                    .sorted(Comparator.comparingDouble(s -> s.pos().distSqr(player.blockPosition())))
                    .limit(64).toList();
        }
        // Was Baritone's path digging something last tick? Read before we reset the keys.
        boolean digging = baritone.getInputOverrideHandler().isInputForcedDown(Input.CLICK_LEFT);
        if (isSafeToCancel) {
            baritone.getInputOverrideHandler().clearAllKeys();
        }
        if (player.containerMenu != player.inventoryMenu) {
            return pause(); // a chest or similar is open; wait for the user
        }

        // Cobwebs first: stuck in one, neither fighting nor walking works well.
        for (BlockPos pos : List.of(player.blockPosition(), player.blockPosition().above())) {
            if (isSafeToCancel && player.level().getBlockState(pos).is(Blocks.COBWEB) && mine(pos)) {
                stopEating();
                return pause();
            }
        }

        PathingCommand command = defend(player, isSafeToCancel);
        if (command == null) {
            command = eat(player, isSafeToCancel);
        }
        if (command == null) {
            command = repair(player, isSafeToCancel);
        }
        if (command != null) {
            return command;
        }
        if (player.getHealth() <= config.minHealth) {
            return pause(); // too hurt to carry on
        }
        return hunt(player, calcFailed, isSafeToCancel, digging);
    }

    /** Remembers blocks that turned to air after we were seen clicking them. */
    private void recordDugBlock() {
        if (diggingAt != null && mc().level.getBlockState(diggingAt).isAir()) {
            dugBlocks.add(diggingAt.immutable());
            if (dugBlocks.size() > MAX_DUG_SHOWN) {
                dugBlocks.remove(dugBlocks.iterator().next());
            }
        }
        diggingAt = baritone.getInputOverrideHandler().isInputForcedDown(Input.CLICK_LEFT)
                ? baritone.getPlayerContext().getSelectedBlock().orElse(null) : null;
    }

    // ---- read by the overlay -----------------------------------------------------------------------------------

    boolean isIn(ClientLevel level) {
        return world == level;
    }

    BlockPos currentTarget() {
        return running ? target : null;
    }

    List<SpawnerScanner.Spawner> visibleTargets() {
        return running ? visibleTargets : List.of();
    }

    Set<BlockPos> minedSpawners() {
        return minedSpawners;
    }

    Set<BlockPos> dugBlocks() {
        return dugBlocks;
    }

    private static PathingCommand pause() {
        return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE);
    }

    private static PathingCommand walkTo(Goal goal) {
        return new PathingCommand(goal, PathingCommandType.FORCE_REVALIDATE_GOAL_AND_PATH);
    }

    private PathingCommand finish(String reason) {
        shutDown(reason);
        return pause();
    }

    private void releaseKeys() {
        baritone.getInputOverrideHandler().clearAllKeys();
        stopEating();
    }

    // ---- defense -----------------------------------------------------------------------------------------------

    private PathingCommand defend(LocalPlayer player, boolean isSafeToCancel) {
        LivingEntity threat = null;
        double best = config.defendRadius;
        for (Entity entity : mc().level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !(entity instanceof Enemy) || living.isDeadOrDying()) {
                continue;
            }
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
            if (NEUTRAL_UNTIL_ANGRY.contains(id) && !(entity instanceof Mob mob && mob.isAggressive())) {
                continue;
            }
            double distance = entity.distanceTo(player);
            if (distance < best && player.hasLineOfSight(entity)) {
                best = distance;
                threat = living;
            }
        }
        if (threat == null) {
            return null;
        }
        if (best > ATTACK_REACH) {
            // Step toward nearby attackers, but never outside the hunting area.
            boolean inside = horizontalSq(threat.blockPosition(), anchor) <= square(leash());
            if (!inside || player.getHealth() <= config.minHealth || eatingTicks >= 0) {
                return null;
            }
            gear.equipSword();
            return walkTo(new GoalNear(threat.blockPosition(), 2));
        }
        if (!isSafeToCancel) {
            return null;
        }
        stopEating();
        gear.equipSword();
        Rotation rotation = RotationUtils.calcRotationFromVec3d(player.getEyePosition(1.0f),
                threat.getBoundingBox().getCenter(), new Rotation(player.getYRot(), player.getXRot()));
        player.setYRot(rotation.getYaw());
        player.setXRot(rotation.getPitch());
        if (player.getAttackStrengthScale(0.5f) >= 0.95f) {
            mc().gameMode.attack(player, threat);
            player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
        }
        return pause();
    }

    // ---- eating ------------------------------------------------------------------------------------------------

    private PathingCommand eat(LocalPlayer player, boolean isSafeToCancel) {
        int food = player.getFoodData().getFoodLevel();
        if (eatingTicks < 0) {
            boolean hungry = food <= config.eatAtFood
                    || (player.getHealth() < player.getMaxHealth() && food < 18); // needed to regenerate
            if (!hungry || !isSafeToCancel || !player.onGround() || !gear.select(gear.bestFood())) {
                return null;
            }
            eatingTicks = 0;
        }
        mc().options.keyUse.setDown(true); // the game cancels eating if the key is not held
        if (eatingTicks == 0) {
            mc().gameMode.useItem(player, InteractionHand.MAIN_HAND);
        } else if (!player.isUsingItem() || eatingTicks > 80) {
            stopEating();
            return pause();
        }
        eatingTicks++;
        return pause();
    }

    private void stopEating() {
        if (eatingTicks >= 0) {
            mc().options.keyUse.setDown(false);
            eatingTicks = -1;
        }
    }

    // ---- repair ------------------------------------------------------------------------------------------------

    /**
     * XP bottles only repair items with Mending, and only while they are held or worn. So: throw a bottle at our
     * feet, switch back to the damaged tool, and wait for the orbs.
     */
    private PathingCommand repair(LocalPlayer player, boolean isSafeToCancel) {
        if (repairSlot < 0) {
            if (repairGaveUp && ticks % 200 != 0) {
                return null;
            }
            int slot = gear.find(s -> Gear.isTool(s) && Gear.hasMending(s) && Gear.durability(s) < config.repairBelow);
            if (slot < 0 || !gear.has(s -> s.is(Items.EXPERIENCE_BOTTLE))
                    || !isSafeToCancel || !player.onGround() || !gear.select(slot)) {
                return null;
            }
            repairSlot = player.getInventory().getSelectedSlot();
            repairTicks = 0;
            bottlesThrown = 0;
            repairGaveUp = false;
            log("Repairing with XP bottles.");
        }
        ItemStack tool = player.getInventory().getItem(repairSlot);
        int bottle = gear.find(s -> s.is(Items.EXPERIENCE_BOTTLE));
        boolean done = !Gear.hasMending(tool) || Gear.durability(tool) >= config.repairUntil;
        if (done || bottle < 0 || bottlesThrown >= 64) {
            repairGaveUp = !done;
            repairSlot = -1;
            return null;
        }
        if (!isSafeToCancel) {
            return null;
        }
        int phase = repairTicks++ % 12;
        if (phase == 0) {
            if (gear.select(bottle)) {
                player.setXRot(90.0f);
                mc().gameMode.useItem(player, InteractionHand.MAIN_HAND);
                bottlesThrown++;
            }
        } else {
            // If the bottle was in the backpack, select() may have used this hotbar slot. Find the tool again.
            if (!Gear.hasMending(player.getInventory().getItem(repairSlot))) {
                repairSlot = -1;
                return pause();
            }
            player.getInventory().setSelectedSlot(repairSlot);
        }
        return pause();
    }

    // ---- hunting -----------------------------------------------------------------------------------------------

    private PathingCommand hunt(LocalPlayer player, boolean calcFailed, boolean isSafeToCancel, boolean digging) {
        if (!hasPickaxe()) {
            return finish("No usable pickaxe left.");
        }
        // A path may detour, but not far: past the leash, drop the target and head back.
        if (horizontalSq(player.blockPosition(), anchor) > square(leash())) {
            if (target != null) {
                log("The route to " + target.toShortString() + " leads too far away, skipping it.");
                skipped.add(target);
                target = null;
            } else if (calcFailed) {
                return finish("Outside the hunting area with no path back.");
            }
            return walkTo(homeGoal(range / 2));
        }
        if (target != null) {
            checkTarget();
        }
        if (target != null) {
            double distance = Math.sqrt(target.distSqr(player.blockPosition()));
            if (distance < bestDistance - 1) {
                bestDistance = distance;
                noProgressTicks = 0;
            } else {
                noProgressTicks++;
            }
            if (calcFailed || noProgressTicks > GIVE_UP_TICKS || stuckTicks > STUCK_IN_GOAL_TICKS) {
                log("Can't reach " + target.toShortString() + ", skipping it.");
                skipped.add(target);
                target = null;
            }
        }
        if (target == null) {
            // Spawners whose type we can already see come before unverified ones from the cache.
            Optional<SpawnerScanner.Spawner> next = candidates(player.blockPosition()).stream()
                    .min(Comparator.<SpawnerScanner.Spawner, Boolean>comparing(s -> s.mob() == null)
                            .thenComparingDouble(s -> s.pos().distSqr(player.blockPosition())));
            if (next.isEmpty()) {
                if (isLoaded(anchor) && player.blockPosition().distSqr(anchor) <= 9) {
                    return finish("No more target spawners in range.");
                }
                if (calcFailed) {
                    return finish("No more targets, and no path back to the start.");
                }
                return walkTo(homeGoal(2));
            }
            target = next.get().pos();
            confirmed = next.get().mob() != null;
            attacked = false;
            bestDistance = Double.MAX_VALUE;
            noProgressTicks = 0;
            stuckTicks = 0;
            log("Heading to " + (confirmed ? next.get().mob() : "cached, unverified") + " spawner at "
                    + target.toShortString() + ".");
        }

        // While Baritone digs its own way there, keep the matching tool in hand.
        baritone.getPlayerContext().getSelectedBlock()
                .filter(pos -> digging)
                .ifPresent(pos -> gear.equipFor(mc().level.getBlockState(pos)));
        if (!confirmed || !isLoaded(target)) {
            return walkTo(new GoalXZ(target.getX(), target.getZ())); // long range: Y is settled on arrival
        }
        Goal goal = new GoalGetToBlock(target);
        if (isSafeToCancel && player.getEyePosition(1.0f).distanceToSqr(target.getX() + 0.5,
                target.getY() + 0.5, target.getZ() + 0.5) <= MINE_REACH * MINE_REACH && mine(target)) {
            attacked = true;
            stuckTicks = 0;
            return pause();
        }
        if (goal.isInGoal(player.blockPosition())) {
            stuckTicks++; // next to it but no clear line to it
        }
        return walkTo(goal);
    }

    /** Once the target's chunk is loaded, confirm it is still there and is a mob we want. */
    private void checkTarget() {
        if (!isLoaded(target)) {
            return;
        }
        if (!mc().level.getBlockState(target).is(Blocks.SPAWNER)) {
            if (attacked) {
                mined++;
                minedSpawners.add(target);
                log("Mined the spawner at " + target.toShortString() + ".");
            } else {
                log("No spawner at " + target.toShortString() + " any more.");
                skipped.add(target);
            }
            target = null;
        } else if (!confirmed) {
            String mob = SpawnerScanner.mobAt(target);
            if (config.targets.contains(mob)) {
                confirmed = true;
                bestDistance = Double.MAX_VALUE;
            } else {
                log(target.toShortString() + " is a " + (mob.isEmpty() ? "unknown" : mob) + " spawner, skipping.");
                skipped.add(target);
                target = null;
            }
        }
    }

    /** Matching spawners in loaded chunks, plus (in a long-range hunt) unverified ones from Baritone's world cache. */
    private List<SpawnerScanner.Spawner> candidates(BlockPos from) {
        List<SpawnerScanner.Spawner> result = new ArrayList<>();
        for (SpawnerScanner.Spawner s : SpawnerScanner.scan(global ? from : anchor, global ? LOADED_SCAN : range)) {
            if (config.targets.contains(s.mob()) && !skipped.contains(s.pos())
                    && horizontalSq(s.pos(), anchor) <= square(range)) {
                result.add(s);
            }
        }
        if (global) {
            for (BlockPos pos : cachedSpawners()) {
                if (!isLoaded(pos) && !skipped.contains(pos) && horizontalSq(pos, anchor) <= square(range)) {
                    result.add(new SpawnerScanner.Spawner(pos, null));
                }
            }
        }
        return result;
    }

    /** Spawner positions Baritone has saved from chunks seen earlier. It does not record the mob type. */
    private List<BlockPos> cachedSpawners() {
        if (cache == null || ticks - cacheTick >= 100) {
            IWorldData world = baritone.getWorldProvider().getCurrentWorld();
            int regions = range / 512 + 1; // a region is 512 x 512 blocks
            cache = world == null ? List.of() : world.getCachedWorld().getLocationsOf(
                    "spawner", Integer.MAX_VALUE, anchor.getX(), anchor.getZ(), regions * regions);
            cacheTick = ticks;
        }
        return cache;
    }

    private Goal homeGoal(int near) {
        // Far goals must be XZ only: Baritone rewrites others while their chunk is unloaded, restarting the path.
        return isLoaded(anchor) ? new GoalNear(anchor, near) : new GoalXZ(anchor.getX(), anchor.getZ());
    }

    private int leash() {
        return range + (global ? 128 : 16);
    }

    private static boolean isLoaded(BlockPos pos) {
        return mc().level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static long square(long value) {
        return value * value;
    }

    private static long horizontalSq(BlockPos a, BlockPos b) {
        return square(a.getX() - b.getX()) + square(a.getZ() - b.getZ());
    }

    /** Looks at a block and holds left click on it. Returns false if it can't be seen from here. */
    private boolean mine(BlockPos pos) {
        Optional<Rotation> rotation = RotationUtils.reachable(baritone.getPlayerContext(), pos);
        if (rotation.isEmpty()) {
            return false;
        }
        gear.equipFor(mc().level.getBlockState(pos));
        baritone.getLookBehavior().updateTarget(rotation.get(), true);
        if (baritone.getPlayerContext().isLookingAt(pos)
                || baritone.getPlayerContext().playerRotations().isReallyCloseTo(rotation.get())) {
            baritone.getInputOverrideHandler().setInputForceState(Input.CLICK_LEFT, true);
        }
        return true;
    }
}
