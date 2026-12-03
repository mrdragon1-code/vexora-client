/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.commands.commands.DiscordCommand;
import dev.vexora.client.gui.VexoraBackdrop;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.utils.player.TitleScreenCredits;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    public TitleScreenMixin(Component title) {
        super(title);
    }

    /** The Discord button takes the free place after the row of icon buttons. */
    @Inject(method = "init", at = @At("TAIL"))
    private void vexora$addDiscordButton(CallbackInfo ci) {
        if (!VexoraBackdrop.replacesMenus()) return;

        SpriteIconButton last = null;
        for (GuiEventListener child : children()) {
            if (child instanceof SpriteIconButton icon && (last == null || icon.getX() > last.getX())) last = icon;
        }
        if (last == null) return;

        SpriteIconButton discord = SpriteIconButton.builder(Component.literal("Vexora Discord"), _ -> DiscordCommand.openInviteOrTell(), true)
            .width(20)
            .sprite(VexoraClient.identifier("discord"), 15, 15)
            .withTootip()
            .build();
        discord.setPosition(last.getX() + last.getWidth() + 4, last.getY());
        addRenderableWidget(discord);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
    private void vexora$wordmark(LogoRenderer logo, GuiGraphicsExtractor graphics, int screenWidth, float alpha) {
        if (VexoraBackdrop.replacesMenus()) VexoraBackdrop.wordmark(graphics, screenWidth, alpha);
        else logo.extractRenderState(graphics, screenWidth, alpha);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onExtractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
        // Minecraft 26.3 renders startup frames before Minecraft.<init> returns.
        // Vexora initializes its systems at constructor TAIL; credits become
        // available on the first frame after that normal initialization completes.
        Config config = Config.get();
        if (config != null && config.titleScreenCredits.get()) TitleScreenCredits.render(graphics);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        Config config = Config.get();
        if (config != null && config.titleScreenCredits.get() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (TitleScreenCredits.onClicked(event.x(), event.y())) cir.setReturnValue(true);
        }
    }
}
