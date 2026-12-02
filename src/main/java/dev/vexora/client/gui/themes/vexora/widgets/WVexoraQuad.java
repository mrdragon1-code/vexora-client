/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.widgets.WQuad;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraQuad extends WQuad {
    public WVexoraQuad(Color color) {
        super(color);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        renderer.quad(x, y, width, height, color);
    }
}
