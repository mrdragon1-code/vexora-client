/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.commands.commands;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vexora.client.commands.Command;
import dev.vexora.client.systems.config.Config;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import java.net.URI;

/** Opens the Vexora Discord server. The invite link is a setting (Config tab, "discord-invite"), empty until it is filled in. */
public class DiscordCommand extends Command {
    public DiscordCommand() {
        super("discord", "Opens the Vexora Discord server.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            String invite = Config.get().discordInvite.get().trim();

            if (invite.isEmpty()) {
                warning("The Discord invite is not set. Put it in the Config tab, setting \"discord-invite\".");
                return SINGLE_SUCCESS;
            }

            try {
                URI uri = URI.create(invite);
                String scheme = uri.getScheme();
                if (scheme == null || !(scheme.equals("https") || scheme.equals("http"))) {
                    error("The Discord invite must be an http or https link.");
                    return SINGLE_SUCCESS;
                }

                Blaze3D.openUri(uri);
            } catch (IllegalArgumentException e) {
                error("The Discord invite is not a valid link.");
            }

            return SINGLE_SUCCESS;
        });
    }
}
