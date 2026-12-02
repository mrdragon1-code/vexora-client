/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.renderer;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.vexora.CustomFontChangedEvent;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.renderer.text.CustomTextRenderer;
import dev.vexora.client.renderer.text.FontFace;
import dev.vexora.client.renderer.text.FontFamily;
import dev.vexora.client.renderer.text.FontInfo;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.utils.PreInit;
import dev.vexora.client.utils.render.FontUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static dev.vexora.client.VexoraClient.mc;

public class Fonts {
    public static final String[] BUILTIN_FONTS = {"JetBrains Mono", "Comfortaa", "Tw Cen MT", "Pixelation", "Rajdhani Medium"};

    public static String DEFAULT_FONT_FAMILY;
    public static FontFace DEFAULT_FONT;

    public static final List<FontFamily> FONT_FAMILIES = new ArrayList<>();
    public static CustomTextRenderer RENDERER;

    private Fonts() {
    }

    @PreInit
    public static void refresh() {
        FONT_FAMILIES.clear();

        for (String builtinFont : BUILTIN_FONTS) {
            FontUtils.loadBuiltin(FONT_FAMILIES, builtinFont);
        }

        for (String fontPath : FontUtils.getSearchPaths()) {
            FontUtils.loadSystem(FONT_FAMILIES, new File(fontPath));
        }

        FONT_FAMILIES.sort(Comparator.comparing(FontFamily::getName));

        VexoraClient.LOG.info("Found {} font families.", FONT_FAMILIES.size());

        // Vexora's own face is Rajdhani; Comfortaa is the fallback if it cannot be read.
        FontInfo defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[4]);
        if (defaultInfo == null) defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[1]);

        DEFAULT_FONT_FAMILY = defaultInfo.family();
        DEFAULT_FONT = getFamily(DEFAULT_FONT_FAMILY).get(FontInfo.Type.Regular);

        Config config = Config.get();
        load(config != null ? config.font.get() : DEFAULT_FONT);
    }

    public static void load(FontFace fontFace) {
        if (RENDERER != null) {
            if (RENDERER.fontFace.equals(fontFace)) return;
            else RENDERER.destroy();
        }

        try {
            RENDERER = new CustomTextRenderer(fontFace);
            VexoraClient.EVENT_BUS.post(CustomFontChangedEvent.get());
        } catch (Exception e) {
            if (fontFace.equals(DEFAULT_FONT)) {
                throw new RuntimeException("Failed to load default font: " + fontFace, e);
            }

            VexoraClient.LOG.error("Failed to load font: {}", fontFace, e);
            load(Fonts.DEFAULT_FONT);
        }

        if (mc.gui.screen() instanceof WidgetScreen widgetScreen && Config.get().customFont.get()) {
            widgetScreen.invalidate();
        }
    }

    public static FontFamily getFamily(String name) {
        for (FontFamily fontFamily : Fonts.FONT_FAMILIES) {
            if (fontFamily.getName().equalsIgnoreCase(name)) {
                return fontFamily;
            }
        }

        return null;
    }
}
