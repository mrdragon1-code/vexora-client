/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WTopBar;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraTopBar extends WTopBar implements VexoraWidget {
    @Override
    protected Color getButtonColor(boolean pressed, boolean hovered) {
        return theme().backgroundColor.get(pressed, hovered);
    }

    @Override
    protected Color getNameColor() {
        return theme().textColor.get();
    }
}
