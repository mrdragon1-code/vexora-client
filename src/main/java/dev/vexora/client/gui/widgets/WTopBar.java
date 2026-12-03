/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.widgets;

import dev.vexora.client.commands.commands.DiscordCommand;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.tabs.Tab;
import dev.vexora.client.gui.tabs.TabScreen;
import dev.vexora.client.gui.tabs.Tabs;
import dev.vexora.client.gui.widgets.containers.WHorizontalList;
import dev.vexora.client.gui.widgets.pressable.WPressable;
import dev.vexora.client.utils.render.color.Color;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLMouse;

import static dev.vexora.client.VexoraClient.mc;

public abstract class WTopBar extends WHorizontalList {
    protected abstract Color getButtonColor(boolean pressed, boolean hovered);

    protected abstract Color getNameColor();

    public WTopBar() {
        spacing = 0;
    }

    @Override
    public void init() {
        add(new WLogo());

        for (Tab tab : Tabs.get()) {
            add(new WTopBarButton(tab));
        }

        add(new WDiscordButton()).widget().tooltip = "Join the Vexora Discord server.";
    }

    /** The Vexora mark at the start of the bar, square and as tall as the tab buttons. */
    protected class WLogo extends WWidget {
        @Override
        protected void onCalculateSize() {
            double size = pad() + theme.textHeight() + pad();
            width = size;
            height = size;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double inset = pad() * 0.5;
            renderer.quad(x, y, width, height, getButtonColor(false, false));
            renderer.quad(x + inset, y + inset, width - inset * 2, height - inset * 2, GuiRenderer.VEXORA, getNameColor());
        }
    }

    /** The Discord mark at the end of the bar: opens the server invite in the browser. */
    protected class WDiscordButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            double size = pad() + theme.textHeight() + pad();
            width = size;
            height = size;
        }

        @Override
        protected void onPressed(int button) {
            String problem = DiscordCommand.openInvite();
            if (problem != null) tooltip = problem;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double inset = pad() * 0.5;
            renderer.quad(x, y, width, height, getButtonColor(pressed, mouseOver));
            renderer.quad(x + inset, y + inset, width - inset * 2, height - inset * 2, GuiRenderer.DISCORD, getNameColor());
        }
    }

    protected class WTopBarButton extends WPressable {
        private final Tab tab;

        public WTopBarButton(Tab tab) {
            this.tab = tab;
        }

        @Override
        protected void onCalculateSize() {
            double pad = pad();

            width = pad + theme.textWidth(tab.name) + pad;
            height = pad + theme.textHeight() + pad;
        }

        @Override
        protected void onPressed(int button) {
            Screen screen = mc.gui.screen();

            if (!(screen instanceof TabScreen tabScreen) || tabScreen.tab != tab) {
                double mouseX = mc.mouseHandler.xpos();
                double mouseY = mc.mouseHandler.ypos();

                tab.openScreen(theme);
                SDLMouse.SDL_WarpMouseInWindow(mc.getWindow().handle(), (float) mouseX, (float) mouseY);
            }
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double pad = pad();
            Color color = getButtonColor(pressed || (mc.gui.screen() instanceof TabScreen tabScreen && tabScreen.tab == tab), mouseOver);

            renderer.quad(x, y, width, height, color);
            renderer.text(tab.name, x + pad, y + pad, getNameColor(), false);
        }
    }
}
