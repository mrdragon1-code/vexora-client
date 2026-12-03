/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.gui.widgets.containers.WWindow;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraWindow extends WWindow implements VexoraWidget {
    public WVexoraWindow(WWidget icon, String title) {
        super(icon, title);
    }

    @Override
    protected WHeader header(WWidget icon) {
        return new WVexoraHeader(icon);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (expanded || animProgress > 0) {
            if (theme().usesStyle()) renderer.patternedPanel(x, y + header.height, width, height - header.height, theme().backgroundColor.get());
            else renderer.quad(x, y + header.height, width, height - header.height, theme().backgroundColor.get());
        }
    }

    private class WVexoraHeader extends WHeader {
        public WVexoraHeader(WWidget icon) {
            super(icon);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            // A header that fades from the header colour into a darker tint, with the accent line fading out to the right.
            Color head = theme().headerColor.get();
            Color tail = new Color((int) (head.r * 0.4), (int) (head.g * 0.4), (int) (head.b * 0.4), head.a);
            renderer.quad(x, y, width, height, head, tail);

            Color accent = theme().accentColor.get();
            Color fade = new Color(accent.r, accent.g, accent.b, 0);
            renderer.quad(x, y + height - theme.scale(2), width, theme.scale(2), accent, fade);
        }
    }
}
