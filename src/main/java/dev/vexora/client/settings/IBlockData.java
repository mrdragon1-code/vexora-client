/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.settings;

import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.utils.misc.IChangeable;
import dev.vexora.client.utils.misc.ICopyable;
import dev.vexora.client.utils.misc.ISerializable;
import net.minecraft.world.level.block.Block;

public interface IBlockData<T extends ICopyable<T> & ISerializable<T> & IChangeable & IBlockData<T>> {
    WidgetScreen createScreen(GuiTheme theme, Block block, BlockDataSetting<T> setting);
}
