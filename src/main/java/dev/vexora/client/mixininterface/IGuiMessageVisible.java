/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

public interface IGuiMessageVisible extends IGuiMessage {
    boolean vexora$isStartOfEntry();

    void vexora$setStartOfEntry(boolean start);
}
