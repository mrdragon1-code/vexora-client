/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.addons;

import dev.vexora.client.VexoraClient;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;

import java.util.ArrayList;
import java.util.List;

public class AddonManager {
    public static final List<VexoraAddon> ADDONS = new ArrayList<>();

    public static void init() {
        // Vexora pseudo addon
        {
            VexoraClient.ADDON = new VexoraAddon() {
                @Override
                public void onInitialize() {}

                @Override
                public String getPackage() {
                    return "dev.vexora.client";
                }

                @Override
                public String getCommit() {
                    String commit = VexoraClient.MOD_META.getCustomValue(VexoraClient.MOD_ID + ":commit").getAsString();
                    return commit.isEmpty() ? null : commit;
                }
            };

            ModMetadata metadata = FabricLoader.getInstance().getModContainer(VexoraClient.MOD_ID).get().getMetadata();

            VexoraClient.ADDON.name = metadata.getName();
            VexoraClient.ADDON.authors = new String[metadata.getAuthors().size()];
            if (metadata.containsCustomValue(VexoraClient.MOD_ID + ":color")) {
                VexoraClient.ADDON.color.parse(metadata.getCustomValue(VexoraClient.MOD_ID + ":color").getAsString());
            }

            int i = 0;
            for (Person author : metadata.getAuthors()) {
                VexoraClient.ADDON.authors[i++] = author.getName();
            }

            ADDONS.add(VexoraClient.ADDON);
        }

        // Addons
        for (EntrypointContainer<VexoraAddon> entrypoint : FabricLoader.getInstance().getEntrypointContainers("vexora", VexoraAddon.class)) {
            ModMetadata metadata = entrypoint.getProvider().getMetadata();
            VexoraAddon addon;
            try {
                addon = entrypoint.getEntrypoint();
            } catch (Throwable throwable) {
                throw new RuntimeException("Exception during addon init \"%s\".".formatted(metadata.getName()), throwable);
            }

            addon.name = metadata.getName();

            if (metadata.getAuthors().isEmpty()) throw new RuntimeException("Addon \"%s\" requires at least 1 author to be defined in it's fabric.mod.json. See https://fabricmc.net/wiki/documentation:fabric_mod_json_spec".formatted(addon.name));
            addon.authors = new String[metadata.getAuthors().size()];

            if (metadata.containsCustomValue(VexoraClient.MOD_ID + ":color")) {
                addon.color.parse(metadata.getCustomValue(VexoraClient.MOD_ID + ":color").getAsString());
            }

            int i = 0;
            for (Person author : metadata.getAuthors()) {
                addon.authors[i++] = author.getName();
            }

            ADDONS.add(addon);
        }
    }
}
