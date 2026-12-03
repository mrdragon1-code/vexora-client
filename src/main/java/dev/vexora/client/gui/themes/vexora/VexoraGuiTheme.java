/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora;

import dev.vexora.client.gui.DefaultSettingsWidgetFactory;
import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.VexoraStyle;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
import dev.vexora.client.gui.themes.vexora.widgets.*;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraDropdown;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraSlider;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraTextBox;
import dev.vexora.client.gui.themes.vexora.widgets.pressable.*;
import dev.vexora.client.gui.utils.AlignmentX;
import dev.vexora.client.gui.utils.CharFilter;
import dev.vexora.client.gui.widgets.*;
import dev.vexora.client.gui.widgets.containers.WSection;
import dev.vexora.client.gui.widgets.containers.WView;
import dev.vexora.client.gui.widgets.containers.WWindow;
import dev.vexora.client.gui.widgets.input.WDropdown;
import dev.vexora.client.gui.widgets.input.WSlider;
import dev.vexora.client.gui.widgets.input.WTextBox;
import dev.vexora.client.gui.widgets.pressable.*;
import dev.vexora.client.renderer.text.TextRenderer;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.accounts.Account;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.render.color.Color;
import dev.vexora.client.utils.render.color.SettingColor;
import org.apache.commons.lang3.SystemUtils;

import java.util.Arrays;
import java.util.function.Function;

import static dev.vexora.client.VexoraClient.mc;

public class VexoraGuiTheme extends GuiTheme {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColors = settings.createGroup("Colors");
    private final SettingGroup sgTextColors = settings.createGroup("Text");
    private final SettingGroup sgBackgroundColors = settings.createGroup("Background");
    private final SettingGroup sgOutline = settings.createGroup("Outline");
    private final SettingGroup sgSeparator = settings.createGroup("Separator");
    private final SettingGroup sgScrollbar = settings.createGroup("Scrollbar");
    private final SettingGroup sgSlider = settings.createGroup("Slider");
    private final SettingGroup sgStarscript = settings.createGroup("Starscript");

    // General

    public final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the GUI.")
        .defaultValue(1)
        .min(0.1)
        .sliderRange(0.1, 4)
        .onSliderRelease()
        .onChanged(_ -> {
            if (mc.gui.screen() instanceof WidgetScreen widgetScreen) widgetScreen.invalidate();
        })
        .build()
    );

    public final Setting<AlignmentX> moduleAlignment = sgGeneral.add(new EnumSetting.Builder<AlignmentX>()
        .name("module-alignment")
        .description("How module titles are aligned.")
        .defaultValue(AlignmentX.Center)
        .build()
    );

    public final Setting<Boolean> categoryIcons = sgGeneral.add(new BoolSetting.Builder()
        .name("category-icons")
        .description("Adds item icons to module categories.")
        .defaultValue(false)
        .build()
    );

    public final Setting<Boolean> modulesHelpText = sgGeneral.add(new BoolSetting.Builder()
        .name("modules-help-text")
        .description("Toggle help text in the modules screen.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> hideHUD = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-HUD")
        .description("Hide HUD when in GUI.")
        .defaultValue(false)
        .build()
    );

    // Colors

    public final Setting<SettingColor> accentColor = color("accent", "Main color of the GUI.", new SettingColor(0, 200, 170));
    public final Setting<SettingColor> headerColor = color("header", "Color of window headers.", new SettingColor(0, 200, 170));
    public final Setting<SettingColor> checkboxColor = color("checkbox", "Color of checkbox.", new SettingColor(0, 200, 170));
    public final Setting<SettingColor> plusColor = color("plus", "Color of plus button.", new SettingColor(50, 255, 50));
    public final Setting<SettingColor> minusColor = color("minus", "Color of minus button.", new SettingColor(255, 50, 50));
    public final Setting<SettingColor> favoriteColor = color("favorite", "Color of checked favorite button.", new SettingColor(250, 215, 0));

    // Text

    public final Setting<SettingColor> textColor = color(sgTextColors, "text", "Color of text.", new SettingColor(255, 255, 255));
    public final Setting<SettingColor> textSecondaryColor = color(sgTextColors, "text-secondary-text", "Color of secondary text.", new SettingColor(150, 150, 150));
    public final Setting<SettingColor> textHighlightColor = color(sgTextColors, "text-highlight", "Color of text highlighting.", new SettingColor(45, 125, 245, 100));
    public final Setting<SettingColor> titleTextColor = color(sgTextColors, "title-text", "Color of title text.", new SettingColor(255, 255, 255));
    public final Setting<SettingColor> loggedInColor = color(sgTextColors, "logged-in-text", "Color of logged in account name.", new SettingColor(45, 225, 45));
    public final Setting<SettingColor> placeholderColor = color(sgTextColors, "placeholder", "Color of placeholder text.", new SettingColor(255, 255, 255, 20));

    // Background

    public final ThreeStateColorSetting backgroundColor = new ThreeStateColorSetting(
        sgBackgroundColors,
        "background",
        new SettingColor(20, 20, 20, 200),
        new SettingColor(30, 30, 30, 200),
        new SettingColor(40, 40, 40, 200)
    );

    public final Setting<SettingColor> moduleBackground = color(sgBackgroundColors, "module-background", "Color of module background when active.", new SettingColor(50, 50, 50));

    // Outline

    public final ThreeStateColorSetting outlineColor = new ThreeStateColorSetting(
        sgOutline,
        "outline",
        new SettingColor(0, 0, 0),
        new SettingColor(10, 10, 10),
        new SettingColor(20, 20, 20)
    );

    // Separator

    public final Setting<SettingColor> separatorText = color(sgSeparator, "separator-text", "Color of separator text", new SettingColor(255, 255, 255));
    public final Setting<SettingColor> separatorCenter = color(sgSeparator, "separator-center", "Center color of separators.", new SettingColor(255, 255, 255));
    public final Setting<SettingColor> separatorEdges = color(sgSeparator, "separator-edges", "Color of separator edges.", new SettingColor(225, 225, 225, 150));

    // Scrollbar

    public final ThreeStateColorSetting scrollbarColor = new ThreeStateColorSetting(
        sgScrollbar,
        "Scrollbar",
        new SettingColor(30, 30, 30, 200),
        new SettingColor(40, 40, 40, 200),
        new SettingColor(50, 50, 50, 200)
    );

    // Slider

    public final ThreeStateColorSetting sliderHandle = new ThreeStateColorSetting(
        sgSlider,
        "slider-handle",
        new SettingColor(VexoraStyle.NightTeal.accent),
        new SettingColor(VexoraStyle.NightTeal.hovered),
        new SettingColor(VexoraStyle.NightTeal.pressed)
    );

    public final Setting<SettingColor> sliderLeft = color(sgSlider, "slider-left", "Color of slider left part.", new SettingColor(VexoraStyle.NightTeal.sliderLeft));
    public final Setting<SettingColor> sliderRight = color(sgSlider, "slider-right", "Color of slider right part.", new SettingColor(50, 50, 50));

    // Starscript

    private final Setting<SettingColor> starscriptText = color(sgStarscript, "starscript-text", "Color of text in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptBraces = color(sgStarscript, "starscript-braces", "Color of braces in Starscript code.", new SettingColor(150, 150, 150));
    private final Setting<SettingColor> starscriptParenthesis = color(sgStarscript, "starscript-parenthesis", "Color of parenthesis in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptDots = color(sgStarscript, "starscript-dots", "Color of dots in starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptCommas = color(sgStarscript, "starscript-commas", "Color of commas in starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptOperators = color(sgStarscript, "starscript-operators", "Color of operators in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptStrings = color(sgStarscript, "starscript-strings", "Color of strings in Starscript code.", new SettingColor(106, 135, 89));
    private final Setting<SettingColor> starscriptNumbers = color(sgStarscript, "starscript-numbers", "Color of numbers in Starscript code.", new SettingColor(104, 141, 187));
    private final Setting<SettingColor> starscriptKeywords = color(sgStarscript, "starscript-keywords", "Color of keywords in Starscript code.", new SettingColor(204, 120, 50));
    private final Setting<SettingColor> starscriptAccessedObjects = color(sgStarscript, "starscript-accessed-objects", "Color of accessed objects (before a dot) in Starscript code.", new SettingColor(152, 118, 170));

    /** The purple sliders of earlier builds: stock colours too, so a style replaces them. */
    private static final SettingColor OLD_SLIDER_LEFT = new SettingColor(100, 35, 170);
    private static final SettingColor OLD_HANDLE = new SettingColor(130, 0, 255);
    private static final SettingColor OLD_HANDLE_HOVERED = new SettingColor(140, 30, 255);
    private static final SettingColor OLD_HANDLE_PRESSED = new SettingColor(150, 60, 255);

    /** The black and white theme keeps its own colours and plain panels, whatever the style. */
    private final boolean mono;

    public VexoraGuiTheme() {
        this("Vexora", false);
    }

    /** @param mono true for the black and white palette; the colour settings stay editable either way */
    public VexoraGuiTheme(String name, boolean mono) {
        super(name);
        this.mono = mono;

        settingsFactory = new DefaultSettingsWidgetFactory(this);
        if (mono) applyMonoPalette();
    }

    private void applyMonoPalette() {
        headerColor.set(new SettingColor(14, 14, 14));
        accentColor.set(new SettingColor(240, 240, 240));
        checkboxColor.set(new SettingColor(240, 240, 240));
        plusColor.set(new SettingColor(215, 215, 215));
        minusColor.set(new SettingColor(130, 130, 130));
        favoriteColor.set(new SettingColor(255, 255, 255));

        textColor.set(new SettingColor(255, 255, 255));
        textSecondaryColor.set(new SettingColor(140, 140, 140));
        textHighlightColor.set(new SettingColor(255, 255, 255, 70));
        titleTextColor.set(new SettingColor(255, 255, 255));
        loggedInColor.set(new SettingColor(225, 225, 225));
        placeholderColor.set(new SettingColor(255, 255, 255, 30));

        backgroundColor.set(new SettingColor(8, 8, 8, 225), new SettingColor(22, 22, 22, 225), new SettingColor(36, 36, 36, 225));
        moduleBackground.set(new SettingColor(58, 58, 58));
        outlineColor.set(new SettingColor(70, 70, 70), new SettingColor(120, 120, 120), new SettingColor(200, 200, 200));

        separatorText.set(new SettingColor(255, 255, 255));
        separatorCenter.set(new SettingColor(255, 255, 255));
        separatorEdges.set(new SettingColor(200, 200, 200, 120));

        scrollbarColor.set(new SettingColor(24, 24, 24, 220), new SettingColor(40, 40, 40, 220), new SettingColor(60, 60, 60, 220));
        sliderHandle.set(new SettingColor(235, 235, 235), new SettingColor(250, 250, 250), new SettingColor(255, 255, 255));
        sliderLeft.set(new SettingColor(215, 215, 215));
        sliderRight.set(new SettingColor(45, 45, 45));
    }

    public boolean usesStyle() {
        return !mono;
    }

    /** Puts the colours of a style on the settings that still hold a stock colour; colours the user picked stay. */
    public void applyStyle(VexoraStyle style) {
        if (mono) return;

        restyle(accentColor, style, s -> s.accent);
        restyle(checkboxColor, style, s -> s.accent);
        restyle(headerColor, style, s -> s.header);
        restyle(sliderLeft, style, s -> s.sliderLeft, OLD_SLIDER_LEFT);
        restyle(sliderHandle.normal, style, s -> s.accent, OLD_HANDLE);
        restyle(sliderHandle.hovered, style, s -> s.hovered, OLD_HANDLE_HOVERED);
        restyle(sliderHandle.pressed, style, s -> s.pressed, OLD_HANDLE_PRESSED);
    }

    private void restyle(Setting<SettingColor> setting, VexoraStyle style, Function<VexoraStyle, SettingColor> color, SettingColor... older) {
        SettingColor value = setting.get();
        boolean stock = Arrays.stream(VexoraStyle.values()).anyMatch(s -> value.equals(color.apply(s))) || Arrays.asList(older).contains(value);
        if (stock) setting.set(new SettingColor(color.apply(style)));
    }

    private Setting<SettingColor> color(SettingGroup group, String name, String description, SettingColor color) {
        return group.add(new ColorSetting(name + "-color", description, color, null, null, null) {
            @Override
            public void reset() {
                super.reset();
                // The stock color is the one of the default style: put the current style's in its place
                applyStyle(VexoraStyle.current());
            }
        });
    }

    private Setting<SettingColor> color(String name, String description, SettingColor color) {
        return color(sgColors, name, description, color);
    }

    // Widgets

    @Override
    public WWindow window(WWidget icon, String title) {
        return w(new WVexoraWindow(icon, title));
    }

    @Override
    public WLabel label(String text, boolean title, double maxWidth) {
        if (maxWidth == 0 && !text.contains("\n")) return w(new WVexoraLabel(text, title));
        return w(new WVexoraMultiLabel(text, title, maxWidth));
    }

    @Override
    public WHorizontalSeparator horizontalSeparator(String text) {
        return w(new WVexoraHorizontalSeparator(text));
    }

    @Override
    public WVerticalSeparator verticalSeparator() {
        return w(new WVexoraVerticalSeparator());
    }

    @Override
    protected WButton button(String text, GuiTexture texture) {
        return w(new WVexoraButton(text, texture));
    }

    @Override
    protected WConfirmedButton confirmedButton(String text, String confirmText, GuiTexture texture) {
        return w(new WVexoraConfirmedButton(text, confirmText, texture));
    }

    @Override
    public WMinus minus() {
        return w(new WVexoraMinus());
    }

    @Override
    public WConfirmedMinus confirmedMinus() {
        return w(new WVexoraConfirmedMinus());
    }

    @Override
    public WPlus plus() {
        return w(new WVexoraPlus());
    }

    @Override
    public WCheckbox checkbox(boolean checked) {
        return w(new WVexoraCheckbox(checked));
    }

    @Override
    public WSlider slider(double value, double min, double max) {
        return w(new WVexoraSlider(value, min, max));
    }

    @Override
    public WTextBox textBox(String text, String placeholder, CharFilter filter, Class<? extends WTextBox.Renderer> renderer) {
        return w(new WVexoraTextBox(text, placeholder, filter, renderer));
    }

    @Override
    public <T> WDropdown<T> dropdown(T[] values, T value) {
        return w(new WVexoraDropdown<>(values, value));
    }

    @Override
    public WTriangle triangle() {
        return w(new WVexoraTriangle());
    }

    @Override
    public WTooltip tooltip(String text) {
        return w(new WVexoraTooltip(text));
    }

    @Override
    public WView view() {
        return w(new WVexoraView());
    }

    @Override
    public WSection section(String title, boolean expanded, WWidget headerWidget) {
        return w(new WVexoraSection(title, expanded, headerWidget));
    }

    @Override
    public WAccount account(WidgetScreen screen, Account<?> account) {
        return w(new WVexoraAccount(screen, account));
    }

    @Override
    public WWidget module(Module module, String title) {
        return w(new WVexoraModule(module, title));
    }

    @Override
    public WQuad quad(Color color) {
        return w(new WVexoraQuad(color));
    }

    @Override
    public WTopBar topBar() {
        return w(new WVexoraTopBar());
    }

    @Override
    public WFavorite favorite(boolean checked) {
        return w(new WVexoraFavorite(checked));
    }

    // Colors

    @Override
    public Color textColor() {
        return textColor.get();
    }

    @Override
    public Color textSecondaryColor() {
        return textSecondaryColor.get();
    }

    //     Starscript

    @Override
    public Color starscriptTextColor() {
        return starscriptText.get();
    }

    @Override
    public Color starscriptBraceColor() {
        return starscriptBraces.get();
    }

    @Override
    public Color starscriptParenthesisColor() {
        return starscriptParenthesis.get();
    }

    @Override
    public Color starscriptDotColor() {
        return starscriptDots.get();
    }

    @Override
    public Color starscriptCommaColor() {
        return starscriptCommas.get();
    }

    @Override
    public Color starscriptOperatorColor() {
        return starscriptOperators.get();
    }

    @Override
    public Color starscriptStringColor() {
        return starscriptStrings.get();
    }

    @Override
    public Color starscriptNumberColor() {
        return starscriptNumbers.get();
    }

    @Override
    public Color starscriptKeywordColor() {
        return starscriptKeywords.get();
    }

    @Override
    public Color starscriptAccessedObjectColor() {
        return starscriptAccessedObjects.get();
    }

    // Other

    @Override
    public TextRenderer textRenderer() {
        return TextRenderer.get();
    }

    @Override
    public double scale(double value) {
        double scaled = value * scale.get();

        if (SystemUtils.IS_OS_MAC) {
            scaled /= (double) mc.getWindow().getWidth() / mc.getWindow().getWidth();
        }

        return scaled;
    }

    @Override
    public boolean categoryIcons() {
        return categoryIcons.get();
    }

    @Override
    public boolean modulesHelpText() {
        return modulesHelpText.get();
    }

    @Override
    public boolean hideHUD() {
        return hideHUD.get();
    }

    public class ThreeStateColorSetting {
        private final Setting<SettingColor> normal, hovered, pressed;

        public ThreeStateColorSetting(SettingGroup group, String name, SettingColor c1, SettingColor c2, SettingColor c3) {
            normal = color(group, name, "Color of " + name + ".", c1);
            hovered = color(group, "hovered-" + name, "Color of " + name + " when hovered.", c2);
            pressed = color(group, "pressed-" + name, "Color of " + name + " when pressed.", c3);
        }

        public void set(SettingColor c1, SettingColor c2, SettingColor c3) {
            normal.set(c1);
            hovered.set(c2);
            pressed.set(c3);
        }

        public SettingColor get() {
            return normal.get();
        }

        public SettingColor get(boolean pressed, boolean hovered, boolean bypassDisableHoverColor) {
            if (pressed) return this.pressed.get();
            return (hovered && (bypassDisableHoverColor || !disableHoverColor)) ? this.hovered.get() : this.normal.get();
        }

        public SettingColor get(boolean pressed, boolean hovered) {
            return get(pressed, hovered, false);
        }
    }
}
