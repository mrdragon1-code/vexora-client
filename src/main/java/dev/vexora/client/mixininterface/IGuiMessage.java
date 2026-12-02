/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

import com.mojang.authlib.GameProfile;

public interface IGuiMessage {
    String vexora$getText();

    int vexora$getId();

    void vexora$setId(int id);

    GameProfile vexora$getSender();

    void vexora$setSender(GameProfile profile);
}
