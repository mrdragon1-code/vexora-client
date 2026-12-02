/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.vexora.client.mixininterface.IGuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiMessage.class)
public abstract class GuiMessageMixin implements IGuiMessage {
    @Shadow
    @Final
    private Component content;
    @Unique
    private int id;
    @Unique
    private GameProfile sender;

    @Override
    public String vexora$getText() {
        return content.getString();
    }

    @Override
    public int vexora$getId() {
        return id;
    }

    @Override
    public void vexora$setId(int id) {
        this.id = id;
    }

    @Override
    public GameProfile vexora$getSender() {
        return sender;
    }

    @Override
    public void vexora$setSender(GameProfile profile) {
        sender = profile;
    }
}
