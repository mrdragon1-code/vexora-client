/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

public interface IClientboundExplodePacket {
    void vexora$setVelocityX(float velocity);

    void vexora$setVelocityY(float velocity);

    void vexora$setVelocityZ(float velocity);
}
