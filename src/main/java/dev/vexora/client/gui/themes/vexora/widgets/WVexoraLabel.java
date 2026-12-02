/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WLabel;

public class WVexoraLabel extends WLabel implements VexoraWidget {
    public WVexoraLabel(String text, boolean title) {
        super(text, title);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (!text.isEmpty()) {
            renderer.text(text, x, y, color != null ? color : (title ? theme().titleTextColor.get() : theme().textColor.get()), title);
        }
    }
}
