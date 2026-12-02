/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vexora.client.commands.Command;
import dev.vexora.client.renderer.Fonts;
import dev.vexora.client.systems.Systems;
import dev.vexora.client.systems.friends.Friend;
import dev.vexora.client.systems.friends.Friends;
import dev.vexora.client.utils.network.Capes;
import dev.vexora.client.utils.network.VexoraExecutor;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

public class ReloadCommand extends Command {
    public ReloadCommand() {
        super("reload", "Reloads many systems.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            warning("Reloading systems, this may take a while.");

            Systems.load();
            Capes.init();
            Fonts.refresh();
            VexoraExecutor.execute(() -> Friends.get().forEach(Friend::updateInfo));

            return SINGLE_SUCCESS;
        });
    }
}
