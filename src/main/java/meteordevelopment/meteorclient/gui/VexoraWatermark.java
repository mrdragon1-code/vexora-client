/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.gui;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.config.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Faint Vexora mark behind the widgets of menu screens: right side on the game menu, centred everywhere else. */
public final class VexoraWatermark {
    private static final Identifier LOGO = MeteorClient.identifier("textures/vexora_large.png");
    private static final int TEXTURE_SIZE = 512;

    private VexoraWatermark() {
    }

    public static void render(Screen screen, GuiGraphicsExtractor graphics) {
        Config config = Config.get();
        if (config == null || !config.menuWatermark.get()) return;

        boolean gameMenu = screen instanceof PauseScreen;
        // Inventories, chests and other in-world interfaces keep their own look.
        if (screen.isInGameUi() && !gameMenu) return;

        int alpha = config.menuWatermarkOpacity.get();
        if (alpha <= 0) return;
        int color = (alpha << 24) | 0xFFFFFF;

        int width = screen.width;
        int height = screen.height;
        int size;
        int x;
        int y;

        if (gameMenu) {
            size = Mth.clamp(Math.min(width / 3, (int) (height * 0.7)), 96, 320);
            x = width - size - Math.max(16, width / 24);
            y = (height - size) / 2;
        } else {
            size = Mth.clamp((int) (Math.min(width, height) * 0.62), 96, 420);
            x = (width - size) / 2;
            y = (height - size) / 2;
        }

        graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0.0F, 0.0F, size, size, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, color);
    }
}
