/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

public interface IServerboundMovePlayerPacket {
    int vexora$getTag();

    void vexora$setTag(int tag);
}
