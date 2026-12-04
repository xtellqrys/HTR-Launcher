package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Objects;

public final class ColorPickerScreen extends MenuScaledScreen {
    private final Screen parent;
    private final ColorSetting setting;
    private final Runnable save;
    private EditBox hexInput;
    private String errorMessage = "";

    public ColorPickerScreen(Screen parent, ColorSetting setting, Runnable save) {
        super(Component.literal("Choose " + setting.label()));
        this.parent = parent;
        this.setting = Objects.requireNonNull(setting, "setting");
        this.save = Objects.requireNonNull(save, "save");
    }

    @Override
    protected void initMenu() {
        int panelWidth = Math.min(420, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - 220) / 2;
        hexInput = new EditBox(this.font, left + 18, top + 44,
                Math.min(190, panelWidth - 132), 20, Component.literal("Hex color"));
        hexInput.setMaxLength(9);
        hexInput.setValue(String.format(Locale.ROOT, "#%08X", setting.value()));
        addRenderableWidget(hexInput);

        int[] palette = palette();
        for (int index = 0; index < palette.length; index++) {
            int row = index / 4;
            int column = index % 4;
            int x = left + 18 + column * 48;
            int y = top + 82 + row * 34;
            int color = palette[index];
            addRenderableWidget(new ColorSwatchButton(x, y, color, color == setting.value(),
                    button -> apply(color)));
        }

        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> applyHex())
                .bounds(left + 18, top + 174, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), button ->
                        apply(setting.defaultValue()))
                .bounds(left + 96, top + 174, 82, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                .bounds(left + panelWidth - 88, top + 174, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        prepareMenuBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "COLOR PICKER", "SELECT A COLOR OR ENTER A HEX VALUE");
        int panelWidth = Math.min(420, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - 220) / 2;
        UiShape.rounded(graphics, left, top, left + panelWidth, top + 220, UiTheme.PANEL, 8);
        graphics.fill(left + 12, top, left + panelWidth - 12, top + 1, UiTheme.ACCENT);
        graphics.text(this.font, setting.label(), left + 18, top + 18, UiTheme.TEXT);
        graphics.text(this.font, "Enter #RRGGBB or #AARRGGBB", left + 18, top + 32, UiTheme.TEXT_MUTED);
        graphics.fill(left + panelWidth - 44, top + 42, left + panelWidth - 20, top + 66, setting.value());
        graphics.text(this.font, String.format(Locale.ROOT, "#%08X", setting.value()),
                left + panelWidth - 112, top + 50, UiTheme.TEXT_SECONDARY);
        if (!errorMessage.isBlank()) {
            graphics.text(this.font, errorMessage, left + 18, top + 151, UiTheme.DANGER);
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private void applyHex() {
        try {
            apply(parseHexColor(hexInput.getValue()));
        } catch (IllegalArgumentException error) {
            errorMessage = error.getMessage();
        }
    }

    static int parseHexColor(String input) {
        String value = input == null ? "" : input.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        if (value.length() == 6) {
            value = "FF" + value;
        }
        if (value.length() != 8) {
            throw new IllegalArgumentException("Use exactly 6 or 8 hexadecimal digits.");
        }
        try {
            return (int) Long.parseLong(value, 16);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("The color contains a non-hexadecimal character.", error);
        }
    }

    private void apply(int color) {
        setting.setValue(color);
        save.run();
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private static int[] palette() {
        return new int[] {
                UiTheme.TEXT,
                UiTheme.ACCENT,
                UiTheme.SUCCESS,
                ThemeRegistry.preset("sunset").accent(),
                ThemeRegistry.preset("ocean").accent(),
                ThemeRegistry.preset("forest").accent(),
                ThemeRegistry.preset("mono").accent(),
                UiTheme.TEXT_MUTED
        };
    }

    private static final class ColorSwatchButton extends Button implements ThemedButtonContent {
        private final int color;
        private final boolean selected;

        private ColorSwatchButton(int x, int y, int color, boolean selected, OnPress onPress) {
            super(x, y, 40, UiButtonRenderer.SMALL_BUTTON_HEIGHT,
                    Component.literal(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF)),
                    onPress, DEFAULT_NARRATION);
            this.color = color;
            this.selected = selected;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        }

        @Override
        public int buttonFillColor() {
            return color;
        }

        @Override
        public boolean isSelected() {
            return selected;
        }
    }
}
