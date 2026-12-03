/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vexora.client.gui.VexoraBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Menu checkboxes in the style. */
@Mixin(Checkbox.class)
public abstract class CheckboxMixin {
    @Redirect(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void vexora$styledBox(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color) {
        if (!VexoraBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height, color);
            return;
        }

        Checkbox box = (Checkbox) (Object) this;
        VexoraBackdrop.checkbox(graphics, x, y, width, box.selected(), box.isFocused(), box.active, box.getAlpha());
    }
}
