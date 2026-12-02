package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ThemeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ThemeEditorScreen extends Screen {
    private static final Pattern HEX_COLOR = Pattern.compile("^#?([0-9a-fA-F]{6})$");

    private final Screen parent;
    private EditBox primaryField;
    private EditBox accentField;
    private EditBox backgroundField;
    private Button radiusLabel;
    private int radius;
    private String status = "";
    private int contentLeft;
    private int contentWidth;

    public ThemeEditorScreen(Screen parent) {
        super(UiTheme.text("HTR Client theme"));
        this.parent = parent;
        ThemeConfig theme = TansClient.currentTheme();
        radius = theme.cornerRadius();
    }

    @Override
    protected void init() {
        contentWidth = Math.min(520, this.width - 32);
        contentLeft = (this.width - contentWidth) / 2;
        int fieldLeft = contentLeft + contentWidth - 180;
        primaryField = createColorField(fieldLeft, 142, TansClient.currentTheme().primaryColor());
        accentField = createColorField(fieldLeft, 194, TansClient.currentTheme().accentColor());
        backgroundField = createColorField(fieldLeft, 246, TansClient.currentTheme().backgroundColor());
        addRenderableWidget(primaryField);
        addRenderableWidget(accentField);
        addRenderableWidget(backgroundField);

        addRenderableWidget(Button.builder(UiTheme.text("−"), button -> {
                    radius = Math.max(2, radius - 1);
                    radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
                })
                .bounds(contentLeft + contentWidth - 180, 304, 34, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        radiusLabel = Button.builder(UiTheme.text("Radius: " + radius), button -> {})
                .bounds(contentLeft + contentWidth - 140, 304, 100, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        radiusLabel.active = false;
        addRenderableWidget(radiusLabel);
        addRenderableWidget(Button.builder(UiTheme.text("+"), button -> {
                    radius = Math.min(20, radius + 1);
                    radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
                })
                .bounds(contentLeft + contentWidth - 34, 304, 34, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(UiTheme.text("Use launcher theme"), button -> resetToLauncherTheme())
                .bounds(contentLeft, this.height - 44, 170, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Apply"), button -> applyTheme())
                .bounds(contentLeft + contentWidth - 166, this.height - 44,
                        76, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(contentLeft + contentWidth - 82, this.height - 44,
                        82, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    private EditBox createColorField(int x, int y, int color) {
        EditBox field = new EditBox(this.font, x, y, 160, 22, UiTheme.text("Hex color"));
        field.setMaxLength(7);
        field.setValue(String.format(Locale.ROOT, "#%06X", color & 0x00FFFFFF));
        field.setHint(UiTheme.text("#RRGGBB"));
        return field;
    }

    private void applyTheme() {
        Integer primary = parseColor(primaryField.getValue());
        Integer accent = parseColor(accentField.getValue());
        Integer background = parseColor(backgroundField.getValue());
        if (primary == null || accent == null || background == null) {
            status = "Enter colors as #RRGGBB (six hexadecimal digits).";
            return;
        }
        try {
            TansClient.saveThemeOverride(new ThemeConfig(primary, accent, background, radius));
            status = "Theme applied and saved.";
        } catch (java.io.IOException error) {
            status = "Could not save theme: " + error.getMessage();
        }
    }

    private void resetToLauncherTheme() {
        ThemeConfig theme = TansClient.launcherTheme();
        try {
            TansClient.resetThemeOverride();
            primaryField.setValue(formatColor(theme.primaryColor()));
            accentField.setValue(formatColor(theme.accentColor()));
            backgroundField.setValue(formatColor(theme.backgroundColor()));
            radius = theme.cornerRadius();
            radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
            status = "Restored the theme supplied by HTR Launcher.";
        } catch (java.io.IOException error) {
            status = "Could not restore launcher theme: " + error.getMessage();
        }
    }

    private static Integer parseColor(String value) {
        Matcher matcher = HEX_COLOR.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        return 0xFF000000 | Integer.parseInt(matcher.group(1), 16);
    }

    private static String formatColor(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0x00FFFFFF);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0x99070A10);
        UiShape.rounded(graphics, contentLeft - 12, 38, contentLeft + contentWidth + 12,
                this.height - 30, UiTheme.BORDER, UiTheme.RADIUS_LARGE);
        UiShape.rounded(graphics, contentLeft - 11, 39, contentLeft + contentWidth + 11,
                this.height - 31, UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        graphics.drawString(this.font, UiTheme.text("HTR Client theme"), contentLeft, 58, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text("Set a custom palette for the in-game HTR interface."),
                contentLeft, 78,
                UiTheme.TEXT_SECONDARY);

        drawColorRow(graphics, "Primary", primaryField, 118);
        drawColorRow(graphics, "Accent", accentField, 170);
        drawColorRow(graphics, "Background", backgroundField, 222);
        graphics.drawString(this.font, UiTheme.text("Corner radius"), contentLeft, 311, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text(
                "Changes apply to HTR Client screens and the optional vanilla screen theme."),
                contentLeft, 346, UiTheme.TEXT_MUTED);
        if (!status.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(status), contentLeft, this.height - 62,
                    status.startsWith("Could not") || status.startsWith("Enter")
                            ? 0xFFFF7777
                            : UiTheme.TEXT_SECONDARY);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    private void drawColorRow(GuiGraphics graphics, String label, EditBox field, int y) {
        graphics.drawString(this.font, UiTheme.text(label), contentLeft, y, UiTheme.TEXT_SECONDARY);
        int swatch = parseColor(field.getValue()) == null ? UiTheme.CARD : parseColor(field.getValue());
        UiShape.rounded(graphics, contentLeft + contentWidth - 206, y - 2,
                contentLeft + contentWidth - 186, y + 18, swatch, 4);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
