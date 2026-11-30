package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class UiPreferencesScreen extends Screen {
    private final Screen parent;
    private int panelLeft;
    private int panelWidth;

    public UiPreferencesScreen(Screen parent) {
        super(Component.literal("HTR UI settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(540, this.width - 32);
        panelLeft = (this.width - panelWidth) / 2;
        int controlWidth = 250;
        int controlLeft = panelLeft + panelWidth - controlWidth;
        ClientPreferences preferences = TansClient.preferences();

        addRenderableWidget(Button.builder(Component.literal(screenThemeLabel()), button -> {
                    preferences.vanillaUiEnabled().setValue(!preferences.vanillaUiEnabled().value());
                    button.setMessage(Component.literal(screenThemeLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, 112, controlWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(blurLabel()), button -> {
                    preferences.vanillaUiBlurEnabled().setValue(!preferences.vanillaUiBlurEnabled().value());
                    button.setMessage(Component.literal(blurLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, 152, controlWidth, 22)
                .build());

        addRenderableWidget(Button.builder(Component.literal("Tint opacity −"), button ->
                        adjust(preferences.vanillaUiOpacity(), -1))
                .bounds(controlLeft, 192, 122, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(opacityLabel()), button -> {})
                .bounds(controlLeft + 128, 192, 122, 22)
                .build()).active = false;
        addRenderableWidget(Button.builder(Component.literal("Text scale −"), button ->
                        adjust(preferences.vanillaUiTextScale(), -1))
                .bounds(controlLeft, 232, 122, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(textScaleLabel()), button -> {})
                .bounds(controlLeft + 128, 232, 122, 22)
                .build()).active = false;
        addRenderableWidget(Button.builder(Component.literal("Tint opacity +"), button ->
                        adjust(preferences.vanillaUiOpacity(), 1))
                .bounds(controlLeft, 272, 122, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Text scale +"), button ->
                        adjust(preferences.vanillaUiTextScale(), 1))
                .bounds(controlLeft + 128, 272, 122, 22)
                .build());

        addRenderableWidget(Button.builder(Component.literal(shadowLabel()), button -> {
                    preferences.vanillaUiTextShadow().setValue(!preferences.vanillaUiTextShadow().value());
                    button.setMessage(Component.literal(shadowLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, 312, controlWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(unicodeFontLabel()), button -> {
                    Minecraft client = Minecraft.getInstance();
                    client.options.forceUnicodeFont().set(!client.options.forceUnicodeFont().get());
                    client.options.save();
                    button.setMessage(Component.literal(unicodeFontLabel()));
                })
                .bounds(controlLeft, 352, controlWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(optionsLayoutLabel()), button -> {
                    preferences.vanillaOptionsLayout().setValue(!preferences.vanillaOptionsLayout().value());
                    button.setMessage(Component.literal(optionsLayoutLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, 392, controlWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(pauseLayoutLabel()), button -> {
                    preferences.vanillaPauseLayout().setValue(!preferences.vanillaPauseLayout().value());
                    button.setMessage(Component.literal(pauseLayoutLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, 432, controlWidth, 22)
                .build());

        addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                .bounds(panelLeft + panelWidth - 82, this.height - 44, 82, 22)
                .build());
    }

    private void adjust(NumberSetting setting, int direction) {
        setting.setValue(Math.max(
                setting.minimum(),
                Math.min(setting.maximum(), setting.value() + setting.step() * direction)
        ));
        TansClient.saveModuleConfig();
        Minecraft.getInstance().setScreen(new UiPreferencesScreen(parent));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0x99070A10);
        UiShape.rounded(graphics, panelLeft - 12, 38, panelLeft + panelWidth + 12,
                this.height - 30, UiTheme.BORDER, UiTheme.RADIUS_LARGE);
        UiShape.rounded(graphics, panelLeft - 11, 39, panelLeft + panelWidth + 11,
                this.height - 31, UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        graphics.drawString(this.font, "HTR game UI", panelLeft, 58, UiTheme.TEXT);
        graphics.drawString(this.font,
                "Color, blur, and text options apply while Minecraft menu screens are open.",
                panelLeft, 80, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, "Screen theme", panelLeft, 118, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Menu background blur", panelLeft, 158, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Tint opacity", panelLeft, 198, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Text size", panelLeft, 238, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Text shadow", panelLeft, 318, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Font rendering", panelLeft, 358, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Root Options layout", panelLeft, 398, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, "Pause menu layout", panelLeft, 438, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font,
                "Blur strength uses Minecraft's Video > Menu Background Blur option.",
                panelLeft, 472, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font,
                "Unicode uses Minecraft's built-in font; layout changes apply next time you open that screen.",
                panelLeft, 488, UiTheme.TEXT_MUTED);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    private static String screenThemeLabel() {
        return "Theme vanilla screens: " + (TansClient.preferences().vanillaUiEnabled().value() ? "On" : "Off");
    }

    private static String blurLabel() {
        return "Blur menu backgrounds: "
                + (TansClient.preferences().vanillaUiBlurEnabled().value() ? "On" : "Off");
    }

    private static String opacityLabel() {
        return String.format(Locale.ROOT, "%.0f%%", TansClient.preferences().vanillaUiOpacity().value() * 100);
    }

    private static String textScaleLabel() {
        return String.format(Locale.ROOT, "%.0f%%", TansClient.preferences().vanillaUiTextScale().value() * 100);
    }

    private static String shadowLabel() {
        return "Screen text shadow: "
                + (TansClient.preferences().vanillaUiTextShadow().value() ? "On" : "Off");
    }

    private static String unicodeFontLabel() {
        return "Unicode font: "
                + (Minecraft.getInstance().options.forceUnicodeFont().get() ? "On" : "Off");
    }

    private static String optionsLayoutLabel() {
        return "Use vanilla Options layout: "
                + (TansClient.preferences().vanillaOptionsLayout().value() ? "On" : "Off");
    }

    private static String pauseLayoutLabel() {
        return "Use vanilla pause layout: "
                + (TansClient.preferences().vanillaPauseLayout().value() ? "On" : "Off");
    }
}
