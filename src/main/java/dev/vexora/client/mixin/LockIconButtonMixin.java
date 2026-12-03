/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vexora.client.gui.VexoraBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The difficulty lock in the style. */
@Mixin(LockIconButton.class)
public abstract class LockIconButtonMixin {
    @Redirect(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vexora$styledLock(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height) {
        if (!VexoraBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }

        LockIconButton button = (LockIconButton) (Object) this;
        VexoraBackdrop.lock(graphics, x, y, width, height, button.isLocked(), button.isHoveredOrFocused(), button.active, button.getAlpha());
    }
}
