package dev.spawnerhunter;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.command.manager.ICommandManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.network.chat.Component;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class SpawnerHunterClient implements ClientModInitializer {
    private HunterConfig config;
    private HunterProcess process;

    @Override
    public void onInitializeClient() {
        config = HunterConfig.load();
        Overlay.register();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                literal("spawnerhunter")
                        .then(literal("overlay").executes(context -> {
                            config.overlay = !config.overlay;
                            config.save();
                            context.getSource().sendFeedback(Component.literal("Overlay " + (config.overlay ? "on" : "off")));
                            return 1;
                        }))
                        .then(literal("status").executes(context -> {
                            context.getSource().sendFeedback(Component.literal(process().status()));
                            return 1;
                        }))));
        // Baritone does not exist yet while mods are initializing, so hook "#mine" once the game has started.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> registerMineCommand());
    }

    private void registerMineCommand() {
        IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
        ICommandManager commands = baritone.getCommandManager();
        // The registry searches newest first, so this takes over the name "mine".
        commands.getRegistry().register(
                new SpawnerMineCommand(baritone, commands.getCommand("mine"), process(), config));
    }

    /** Created on first use, because Baritone is not ready while mods are still initializing. */
    private HunterProcess process() {
        if (process == null) {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            process = new HunterProcess(baritone, config);
            baritone.getPathingControlManager().registerProcess(process);
            baritone.getGameEventHandler().registerEventListener(new Overlay(baritone, process, config));
        }
        return process;
    }
}
