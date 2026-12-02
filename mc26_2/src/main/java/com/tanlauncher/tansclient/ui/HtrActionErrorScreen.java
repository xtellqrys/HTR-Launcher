package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
                        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent))
                .bounds((width - buttonWidth) / 2, height / 2 + 36, buttonWidth, 20)
                .build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, UiTheme.withAlpha(UiTheme.BG, 0xED));
        graphics.centeredText(font, "That action couldn't be completed.",
                width / 2, height / 2 - 24, UiTheme.TEXT);
        graphics.centeredText(font, "Your game is still running. See latest.log for details.",
                width / 2, height / 2 - 8, UiTheme.TEXT_SECONDARY);
        graphics.centeredText(font, "Error: " + errorType, width / 2, height / 2 + 8, UiTheme.TEXT_MUTED);
        graphics.centeredText(font,
                UiText.clamp(font, errorMessage, Math.max(1, width - 32)),
                width / 2, height / 2 + 20, UiTheme.TEXT_MUTED);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }
}
