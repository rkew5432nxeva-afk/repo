package com.unbreakable.miner.command;

import com.unbreakable.miner.config.ModConfig;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Handles Baritone-style "#" chat commands locally on the client:
 *   #mine skeleton spawner
 *   #mine spider spawner
 *   #mine diamond_ore
 *   #stop
 */
public final class ChatPrefixCommands {
    private ChatPrefixCommands() {}

    public static void register(ModConfig config) {
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (message == null || !message.startsWith("#")) {
                return true; // Let normal chat messages pass through
            }

            handleCommand(message.trim(), config);
            return false; // Cancel sending "#" commands to server chat
        });
    }

    private static void handleCommand(String raw, ModConfig config) {
        String lower = raw.toLowerCase(Locale.ROOT);
        Minecraft mc = Minecraft.getInstance();

        if (lower.equals("#stop")) {
            config.enabled = false;
            config.targetSpawnerEntity = "";
            config.targetBlockId = "";
            notify(mc, "[USM] Stopped.");
            return;
        }

        if (lower.startsWith("#mine ")) {
            String arg = lower.substring("#mine ".length()).trim();
            if (arg.isEmpty()) {
                notify(mc, "[USM] Usage: #mine <mob> spawner  OR  #mine <block_id>");
                return;
            }

            // Specific spawner syntax: "#mine skeleton spawner" or "#mine spider spawner"
            if (arg.endsWith(" spawner")) {
                String mobName = arg.substring(0, arg.length() - " spawner".length()).trim();
                if (mobName.isEmpty()) {
                    notify(mc, "[USM] Please specify a mob name, e.g. #mine skeleton spawner");
                    return;
                }
                String entityId = mobName.contains(":") ? mobName : "minecraft:" + mobName.replace(' ', '_');
                config.targetSpawnerEntity = entityId;
                config.targetBlockId = "";
                config.enabled = true;
                notify(mc, "[USM] Mining ONLY spawners of type: " + entityId);
                return;
            }

            // Standard block/item mining syntax: "#mine diamond_ore"
            String blockId = arg.contains(":") ? arg : "minecraft:" + arg.replace(' ', '_');
            config.targetBlockId = blockId;
            config.targetSpawnerEntity = "";
            config.enabled = true;
            notify(mc, "[USM] Mining block: " + blockId);
            return;
        }

        notify(mc, "[USM] Unknown command. Use #mine <mob> spawner, #mine <block>, or #stop");
    }

    private static void notify(Minecraft mc, String msg) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(msg), false);
        }
    }
}
