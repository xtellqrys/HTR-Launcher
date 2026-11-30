package com.tanlauncher.tansclient.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class KeybindManagerScreen extends Screen {
    private final Screen parent;
    private final List<Binding> bindings;
    private Binding awaiting;
    private Button captureButton;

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
        int left = (width - 360) / 2;
        for (int index = 0; index < bindings.size(); index++) {
            Binding binding = bindings.get(index);
            int y = 88 + index * 38;
            Button capture = Button.builder(keyText(binding), button -> {
                        awaiting = binding;
                        captureButton = button;
                        button.setMessage(Component.literal("Press a key... (Esc cancels)"));
                    })
                    .bounds(left + 170, y, 150, 22)
                    .build();
            addRenderableWidget(capture);
            addRenderableWidget(Button.builder(Component.literal("Reset"), button -> {
                        binding.key().setKey(binding.key().getDefaultKey());
                        KeyMapping.resetMapping();
                        saveKeys();
                        capture.setMessage(keyText(binding));
                    })
                    .bounds(left + 326, y, 64, 22)
                    .build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + 130, 88 + bindings.size() * 38 + 18, 100, 22)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        UiShape.rounded(graphics, (width - 420) / 2, 48, (width + 420) / 2,
                142 + bindings.size() * 38, UiTheme.PANEL, 12);
        graphics.drawCenteredString(font, "HTR keybinds", width / 2, 60, UiTheme.TEXT);
        for (int index = 0; index < bindings.size(); index++) {
            graphics.drawString(font, bindings.get(index).label(), (width - 360) / 2,
                    95 + index * 38, UiTheme.TEXT);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (awaiting == null) {
            return super.keyPressed(event);
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            Binding cancelled = awaiting;
            awaiting = null;
            captureButton.setMessage(keyText(cancelled));
            captureButton = null;
            return true;
        }
        awaiting.key().setKey(InputConstants.getKey(event));
        KeyMapping.resetMapping();
        saveKeys();
        captureButton.setMessage(keyText(awaiting));
        awaiting = null;
        captureButton = null;
        return true;
    }

    private static Component keyText(Binding binding) {
        return Component.literal(binding.key().getTranslatedKeyMessage().getString());
    }

    private static void saveKeys() {
        Minecraft.getInstance().options.save();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    private record Binding(String label, KeyMapping key) {}
}
