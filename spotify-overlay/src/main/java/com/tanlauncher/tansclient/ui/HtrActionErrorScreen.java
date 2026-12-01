package com.tanlauncher.tansclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class HtrActionErrorScreen extends Screen {
    private final Screen parent;
    private final String errorType;
    private final String errorMessage;

    public HtrActionErrorScreen(Screen parent, RuntimeException error) {
        super(Component.literal("HTR action error"));
        this.parent = parent;
        this.errorType = error.getClass().getSimpleName();
        this.errorMessage = error.getMessage() == null ? "No additional details." : error.getMessage();
    }

    @Override
    protected void init() {
        int buttonWidth = 120;
        addRenderableWidget(Button.builder(Component.literal("Back"), button ->
                        Minecraft.getInstance().setScreen(parent))
                .bounds((width - buttonWidth) / 2, height / 2 + 36, buttonWidth, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xED10131A);
        graphics.drawCenteredString(font, "That action couldn't be completed.", width / 2, height / 2 - 24, 0xFFF2F3F6);
        graphics.drawCenteredString(font, "Your game is still running. See latest.log for details.",
                width / 2, height / 2 - 8, 0xFFADB4C0);
        graphics.drawCenteredString(font, "Error: " + errorType, width / 2, height / 2 + 8, 0xFF818A98);
        graphics.drawCenteredString(font,
                UiText.clamp(font, errorMessage, Math.max(1, width - 32)),
                width / 2, height / 2 + 20, 0xFF818A98);
        super.render(graphics, mouseX, mouseY, delta);
    }
}
