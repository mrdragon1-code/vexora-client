/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.commands.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vexora.client.commands.Command;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.systems.modules.render.seedxray.SeedXray;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

/** {@code .seed}: shows the seed state of Seed XRay, sets a seed, restarts the automatic detection or forgets the seed. */
public class SeedCommand extends Command {
    public SeedCommand() {
        super("seed", "Shows or sets the world seed used by Seed XRay.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            SeedXray module = module();
            String seed = module.seedText().isBlank() ? "none" : module.seedText();
            info("Seed XRay is %s. Seed: %s. Status: %s.", module.isActive() ? "on" : "off", seed, module.getInfoString());
            return SINGLE_SUCCESS;
        });

        builder.then(literal("detect").executes(_ -> {
            SeedXray module = module();
            module.restartAutoDetect();
            if (!module.isActive()) module.enable();
            info("Looking for the seed again.");
            return SINGLE_SUCCESS;
        }));

        builder.then(literal("clear").executes(_ -> {
            SeedXray module = module();
            module.setSeedText("");
            module.restartAutoDetect();
            info("Seed forgotten.");
            return SINGLE_SUCCESS;
        }));

        builder.then(argument("seed", StringArgumentType.greedyString()).executes(context -> {
            SeedXray module = module();
            module.setSeedText(StringArgumentType.getString(context, "seed"));
            if (!module.isActive()) module.enable();
            info("Seed set to %s.", module.seedText());
            return SINGLE_SUCCESS;
        }));
    }

    private static SeedXray module() {
        return Modules.get().get(SeedXray.class);
    }
}
