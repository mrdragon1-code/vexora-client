/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.gui.widgets.containers.WSection;
import dev.vexora.client.gui.widgets.pressable.WTriangle;

public class WVexoraSection extends WSection {
    public WVexoraSection(String title, boolean expanded, WWidget headerWidget) {
        super(title, expanded, headerWidget);
    }

    @Override
    protected WHeader createHeader() {
        return new WVexoraHeader(title);
    }

    protected class WVexoraHeader extends WHeader {
        private WTriangle triangle;

        public WVexoraHeader(String title) {
            super(title);
        }

        @Override
        public void init() {
            add(theme.horizontalSeparator(title)).expandX();

            if (headerWidget != null) add(headerWidget);

            triangle = new WHeaderTriangle();
            triangle.theme = theme;
            triangle.action = this::onClick;

            add(triangle);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            triangle.rotation = (1 - animProgress) * -90;
        }
    }

    protected static class WHeaderTriangle extends WTriangle implements VexoraWidget {
        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            renderer.rotatedQuad(x, y, width, height, rotation, GuiRenderer.TRIANGLE, theme().textColor.get());
        }
    }
}
