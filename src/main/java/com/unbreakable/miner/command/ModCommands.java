package com.unbreakable.miner.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.unbreakable.miner.config.ModConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;

public final class ModCommands {
    private ModCommands() {}

    public static void register(ModConfig config) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(
                ClientCommands.literal("usm")
                    .then(ClientCommands.literal("spawner")
                        .then(ClientCommands.argument("entity_id", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String entity = StringArgumentType.getString(ctx, "entity_id").trim();
                                config.targetSpawnerEntity = entity.contains(":") ? entity : "minecraft:" + entity;
                                config.targetBlockId = "";
                                config.enabled = true;
                                ctx.getSource().sendFeedback(Component.literal("[USM] Target spawner set to: " + config.targetSpawnerEntity));
                                return 1;
                            })))
                    .then(ClientCommands.literal("mine")
                        .then(ClientCommands.argument("block_id", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String block = StringArgumentType.getString(ctx, "block_id").trim();
                                config.targetBlockId = block.contains(":") ? block : "minecraft:" + block;
                                config.targetSpawnerEntity = "";
                                config.enabled = true;
                                ctx.getSource().sendFeedback(Component.literal("[USM] Target block set to: " + config.targetBlockId));
                                return 1;
                            })))
                    .then(ClientCommands.literal("backfill")
                        .then(ClientCommands.literal("on").executes(ctx -> {
                            config.backfillEnabled = true;
                            ctx.getSource().sendFeedback(Component.literal("[USM] Backfill ON"));
                            return 1;
                        }))
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            config.backfillEnabled = false;
                            ctx.getSource().sendFeedback(Component.literal("[USM] Backfill OFF"));
                            return 1;
                        })))
                    .then(ClientCommands.literal("stop")
                        .executes(ctx -> {
                            config.enabled = false;
                            config.targetSpawnerEntity = "";
                            config.targetBlockId = "";
                            ctx.getSource().sendFeedback(Component.literal("[USM] Stopped."));
                            return 1;
                        }))
            )
        );
    }
}
