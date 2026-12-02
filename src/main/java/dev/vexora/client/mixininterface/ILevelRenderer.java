/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

import com.mojang.blaze3d.pipeline.RenderTarget;

public interface ILevelRenderer {
    void vexora$pushEntityOutlineFramebuffer(RenderTarget framebuffer);

    void vexora$popEntityOutlineFramebuffer();
}
