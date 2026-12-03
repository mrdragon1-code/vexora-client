/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.mixin;

import dev.vexora.client.gui.VexoraBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void vexora$styledButton(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!VexoraBackdrop.replacesMenus()) return;

        AbstractButton button = (AbstractButton) (Object) this;
        VexoraBackdrop.button(graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(), button.isHoveredOrFocused(), button.active, button.getAlpha());
        ci.cancel();
    }
}
