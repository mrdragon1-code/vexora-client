/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.settings;

import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.utils.misc.ICopyable;
import dev.vexora.client.utils.misc.ISerializable;

public interface IGeneric<T extends IGeneric<T>> extends ICopyable<T>, ISerializable<T> {
    WidgetScreen createScreen(GuiTheme theme, GenericSetting<T> setting);
}
