/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.pressable;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.pressable.WCheckbox;
import net.minecraft.util.Mth;

public class WVexoraCheckbox extends WCheckbox implements VexoraWidget {
    private double animProgress;

    public WVexoraCheckbox(boolean checked) {
        super(checked);
        animProgress = checked ? 1 : 0;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VexoraGuiTheme theme = theme();

        animProgress += (checked ? 1 : -1) * delta * 14;
        animProgress = Mth.clamp(animProgress, 0, 1);

        renderBackground(renderer, this, pressed, mouseOver);

        if (animProgress > 0) {
            double cs = (width - theme.scale(2)) / 1.75 * animProgress;
            renderer.quad(x + (width - cs) / 2, y + (height - cs) / 2, cs, cs, theme.checkboxColor.get());
        }
    }
}
