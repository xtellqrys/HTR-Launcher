package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class UiPreferencesScreen extends Screen {
    private static final int PANEL_WIDTH = 640;
    private static final int PANEL_HEIGHT = 520;
    private static final int CONTROL_WIDTH = 250;
    private static final int ROW_GAP = 36;

    private final Screen parent;
    private HtrScreenChrome.Panel panel;
    private int contentTop;
    private int controlLeft;

    public UiPreferencesScreen(Screen parent) {
        super(UiTheme.text("HTR UI settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panel = HtrScreenChrome.layout(this.width, this.height, PANEL_WIDTH, PANEL_HEIGHT);
        contentTop = panel.top() + 88;
        controlLeft = panel.left() + panel.width() - CONTROL_WIDTH - UiTheme.SPACE_4;
        int controlWidth = Math.min(CONTROL_WIDTH, panel.width() - UiTheme.SPACE_4 * 2);
        ClientPreferences preferences = TansClient.preferences();

        addRenderableWidget(Button.builder(UiTheme.text(screenThemeLabel()), button -> {
                    preferences.vanillaUiEnabled().setValue(!preferences.vanillaUiEnabled().value());
                    button.setMessage(UiTheme.text(screenThemeLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(0), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(blurLabel()), button -> {
                    preferences.vanillaUiBlurEnabled().setValue(!preferences.vanillaUiBlurEnabled().value());
                    button.setMessage(UiTheme.text(blurLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(1), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(launcherThemeLabel()), button -> {
                    preferences.useLauncherTheme().setValue(!preferences.useLauncherTheme().value());
                    TansClient.applyConfiguredTheme();
                    button.setMessage(UiTheme.text(launcherThemeLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(2), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(animatedBackgroundLabel()), button -> {
                    preferences.animatedBackground().setValue(!preferences.animatedBackground().value());
                    button.setMessage(UiTheme.text(animatedBackgroundLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(3), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(UiTheme.text("−"), button -> adjust(preferences.vanillaUiOpacity(), -1))
                .bounds(controlLeft, rowY(4), 78, UiTheme.CONTROL_HEIGHT)
                .build());
        Button opacityValue = Button.builder(UiTheme.text(opacityLabel()), button -> {})
                .bounds(controlLeft + 86, rowY(4), 78, UiTheme.CONTROL_HEIGHT)
                .build();
        opacityValue.active = false;
        addRenderableWidget(opacityValue);
        addRenderableWidget(Button.builder(UiTheme.text("+"), button -> adjust(preferences.vanillaUiOpacity(), 1))
                .bounds(controlLeft + 172, rowY(4), 78, UiTheme.CONTROL_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(UiTheme.text("−"), button -> adjust(preferences.vanillaUiTextScale(), -1))
                .bounds(controlLeft, rowY(5), 78, UiTheme.CONTROL_HEIGHT)
                .build());
        Button textScaleValue = Button.builder(UiTheme.text(textScaleLabel()), button -> {})
                .bounds(controlLeft + 86, rowY(5), 78, UiTheme.CONTROL_HEIGHT)
                .build();
        textScaleValue.active = false;
        addRenderableWidget(textScaleValue);
        addRenderableWidget(Button.builder(UiTheme.text("+"), button -> adjust(preferences.vanillaUiTextScale(), 1))
                .bounds(controlLeft + 172, rowY(5), 78, UiTheme.CONTROL_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(UiTheme.text(shadowLabel()), button -> {
                    preferences.vanillaUiTextShadow().setValue(!preferences.vanillaUiTextShadow().value());
                    button.setMessage(UiTheme.text(shadowLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(6), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(unicodeFontLabel()), button -> {
                    Minecraft client = Minecraft.getInstance();
                    client.options.forceUnicodeFont().set(!client.options.forceUnicodeFont().get());
                    client.options.save();
                    button.setMessage(UiTheme.text(unicodeFontLabel()));
                })
                .bounds(controlLeft, rowY(7), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(panel.left() + panel.width() - 96, panel.top() + panel.height() - 36,
                        76, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    private int rowY(int row) {
        return contentTop + row * ROW_GAP;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    private void adjust(NumberSetting setting, int direction) {
        setting.setValue(Math.max(
                setting.minimum(),
                Math.min(setting.maximum(), setting.value() + setting.step() * direction)
        ));
        TansClient.saveModuleConfig();
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), new UiPreferencesScreen(parent));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        panel = HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                PANEL_WIDTH, PANEL_HEIGHT, "HTR GAME UI", "APPEARANCE, ACCESSIBILITY, AND MENU LAYOUT");
        String[] labels = {
                "Use vanilla look",
                "Menu background blur",
                "Use launcher theme",
                "Animated background",
                "Tint opacity",
                "Text size",
                "Text shadow",
                "Font rendering"
        };
        for (int index = 0; index < labels.length; index++) {
            graphics.text(this.font, UiTheme.text(labels[index]),
                    panel.left() + UiTheme.SPACE_4, rowY(index) + UiTheme.SPACE_2, UiTheme.TEXT_SECONDARY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private static String screenThemeLabel() {
        return "Use vanilla look: "
                + (TansClient.preferences().vanillaUiEnabled().value() ? "Off" : "On");
    }

    private static String blurLabel() {
        return "Blur menu backgrounds: "
                + (TansClient.preferences().vanillaUiBlurEnabled().value() ? "On" : "Off");
    }

    private static String launcherThemeLabel() {
        return "Use launcher theme: "
                + (TansClient.preferences().useLauncherTheme().value() ? "On" : "Off");
    }

    private static String animatedBackgroundLabel() {
        return "Animated background: "
                + (TansClient.preferences().animatedBackground().value() ? "On" : "Off");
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

}
