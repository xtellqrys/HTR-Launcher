package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.mojang.blaze3d.platform.InputConstants;
import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class KeybindManagerScreen extends Screen {
    private final Screen parent;
    private final List<Binding> bindings;
    private final List<Button> captureButtons = new ArrayList<>();
    private Binding awaiting;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int rowsTop;
    private int rowHeight;
    private int buttonHeight;

    public KeybindManagerScreen(Screen parent) {
        super(Component.literal("HTR Keybinds"));
        this.parent = parent;
        bindings = List.of(
                new Binding("Open HTR Client", TansClient.menuKey()),
                new Binding("Edit HUD layout", TansClient.hudEditorKey()),
                new Binding("Hold to zoom", TansClient.zoomKey()),
                new Binding("Screenshot helper", TansClient.screenshotKey()),
                new Binding("Hold to freelook", TansClient.freelookKey())
        );
    }

    @Override
    protected void init() {
        captureButtons.clear();
        panelWidth = Math.max(1, Math.min(420, width - 16));
        int contentWidth = Math.max(1, panelWidth - 32);
        rowHeight = Math.max(18, Math.min(38, (height - 90) / bindings.size()));
        buttonHeight = Math.max(14, Math.min(22, rowHeight - 2));
        panelHeight = 64 + bindings.size() * rowHeight;
        panelLeft = (width - panelWidth) / 2;
        panelTop = Math.max(0, (height - panelHeight) / 2);
        rowsTop = panelTop + 35;
        int left = panelLeft + 16;
        int resetWidth = Math.min(64, Math.max(44, contentWidth / 5));
        int labelWidth = contentWidth * 42 / 100;
        int captureWidth = Math.max(1, contentWidth - labelWidth - resetWidth - 8);

        for (int index = 0; index < bindings.size(); index++) {
            Binding binding = bindings.get(index);
            int y = rowsTop + index * rowHeight;
            Button capture = Button.builder(keyText(binding), button -> {
                        awaiting = binding;
                        button.setMessage(UiTheme.text("Press key (Esc clears)"));
                    })
                    .bounds(left + labelWidth + 4, y, captureWidth, buttonHeight)
                    .build();
            addRenderableWidget(capture);
            captureButtons.add(capture);
            addRenderableWidget(Button.builder(Component.literal("Reset"), button -> {
                        binding.key().setKey(binding.key().getDefaultKey());
                        KeyMapping.resetMapping();
                        saveKeys();
                        refreshCaptureButtons();
                    })
                    .bounds(left + labelWidth + 8 + captureWidth, y, resetWidth, buttonHeight)
                    .build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 50, rowsTop + bindings.size() * rowHeight + 4,
                        100, buttonHeight)
                .build());
        refreshCaptureButtons();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        UiShape.rounded(graphics, panelLeft, panelTop, panelLeft + panelWidth,
                panelTop + panelHeight, UiTheme.PANEL, UiTheme.RADIUS_PANEL);
        graphics.centeredText(font, UiTheme.text("HTR keybinds"),
                width / 2, panelTop + 12, UiTheme.TEXT);
        for (int index = 0; index < bindings.size(); index++) {
            graphics.text(font, UiTheme.text(bindings.get(index).label()),
                    panelLeft + 16, rowsTop + index * rowHeight + (buttonHeight - font.lineHeight) / 2,
                    UiTheme.TEXT);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (awaiting == null) {
            return super.keyPressed(event);
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            setCapturedKey(InputConstants.UNKNOWN);
            return true;
        }
        setCapturedKey(InputConstants.getKey(event));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (awaiting != null) {
            setCapturedKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void setCapturedKey(InputConstants.Key key) {
        if (awaiting == null) {
            return;
        }
        awaiting.key().setKey(key);
        KeyMapping.resetMapping();
        saveKeys();
        awaiting = null;
        refreshCaptureButtons();
    }

    private void refreshCaptureButtons() {
        for (int index = 0; index < bindings.size() && index < captureButtons.size(); index++) {
            Binding binding = bindings.get(index);
            Button button = captureButtons.get(index);
            button.setMessage(binding == awaiting
                    ? UiTheme.text("Press key (Esc clears)")
                    : keyText(binding));
            String conflicts = conflictNames(binding);
            button.setTooltip(Tooltip.create(UiTheme.text(conflicts.isEmpty()
                    ? "Press Esc while binding to clear it."
                    : "Conflicts with: " + conflicts)));
        }
    }

    private String conflictNames(Binding binding) {
        if (binding.key().isUnbound()) {
            return "";
        }
        return bindings.stream()
                .filter(other -> other != binding && !other.key().isUnbound()
                        && binding.key().same(other.key()))
                .map(Binding::label)
                .reduce((first, second) -> first + ", " + second)
                .orElse("");
    }

    private static Component keyText(Binding binding) {
        return UiTheme.text(binding.key().isUnbound()
                ? "None"
                : binding.key().getTranslatedKeyMessage().getString());
    }

    private static void saveKeys() {
        Minecraft.getInstance().options.save();
    }

    @Override
    public void onClose() {
        awaiting = null;
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private record Binding(String label, KeyMapping key) {}
}
