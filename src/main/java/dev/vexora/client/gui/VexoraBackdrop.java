/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

import dev.vexora.client.VexoraClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The backdrop behind the Vexora GUI: a dark gradient with a faint teal tint at the top, the large Vexora mark that breathes
 * very slowly and drifts a little against the mouse, a vignette and a thin accent line. No orbs or circles. It draws through
 * the normal screen background pass, so every widget is drawn on top of it.
 */
public final class VexoraBackdrop {
    private static final Identifier LOGO = VexoraClient.identifier("textures/vexora_large.png");
    private static final int LOGO_SIZE = 512;

    private VexoraBackdrop() {
    }

    /** @param progress how far the GUI has opened, 0 to 1; everything fades in with it */
    public static void render(GuiGraphicsExtractor g, int w, int h, int mouseX, int mouseY, double progress) {
        double p = Math.max(0, Math.min(1, progress));
        p = p * p * (3 - 2 * p);
        if (p <= 0.001) return;

        double t = System.nanoTime() / 1.0e9;

        // Base: deep blue-black, darker towards the bottom.
        g.fillGradient(0, 0, w, h, argb(0xC8, 0x05090E, p), argb(0xF0, 0x000000, p));

        // A faint teal tint falling from the top edge.
        g.fillGradient(0, 0, w, (int) (h * 0.45), argb(0x26, 0x00C8AA, p), argb(0x00, 0x00C8AA, p));

        // The mark, breathing slowly, pushed a little against the mouse for depth.
        double logo = Math.min(w, h) * 0.82;
        double offsetX = (mouseX - w / 2.0) / w * -18;
        double offsetY = (mouseY - h / 2.0) / h * -12;
        int logoAlpha = (int) (24 + 7 * Math.sin(t * 0.6));
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, (int) (w / 2.0 - logo / 2 + offsetX), (int) (h / 2.0 - logo / 2 + offsetY), 0.0F, 0.0F,
            (int) logo, (int) logo, LOGO_SIZE, LOGO_SIZE, LOGO_SIZE, LOGO_SIZE, argb(logoAlpha, 0xFFFFFF, p));

        // Vignette.
        g.fillGradient(0, 0, w, (int) (h * 0.24), argb(0xA0, 0x000000, p), argb(0x00, 0x000000, p));
        g.fillGradient(0, (int) (h * 0.76), w, h, argb(0x00, 0x000000, p), argb(0xB0, 0x000000, p));

        // Thin accent line along the top.
        g.fill(0, 0, w, 1, argb(0xB0, 0x00C8AA, p));
    }

    private static int argb(int alpha, int rgb, double fade) {
        int a = Math.max(0, Math.min(255, (int) (alpha * fade)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
