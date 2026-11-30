package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.network.chat.Component;

public final class HtrPauseScreen extends Screen {
    public HtrPauseScreen() {
        super(Component.literal("Paused"));
    }

    @Override
    protected void init() {
        Minecraft client = Minecraft.getInstance();
        HtrScreenChrome.Panel panel = HtrScreenChrome.layout(this.width, this.height, 540, 460);
        int panelWidth = panel.width();
        int buttonWidth = (panelWidth - 56) / 2;
        int left = panel.left() + 20;
        int right = left + buttonWidth + 16;
        int top = panel.top() + 92;
        addRenderableWidget(Button.builder(Component.literal("Back to Game"), button ->
                        client.setScreen(null))
                .bounds(left, top, buttonWidth, 30)
                .build());
        addRenderableWidget(Button.builder(Component.literal("HTR Client"), button ->
                        client.setScreen(new ModuleMenuScreen(
                                this, TansClient.modules(), TansClient::saveModuleConfig)))
                .bounds(right, top, buttonWidth, 30)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Options"), button ->
                        client.setScreen(new HtrOptionsScreen(this)))
                .bounds(left, top + 80, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Edit HUD"), button ->
                        client.setScreen(new HudEditorScreen(
                                this,
                                TansClient.modules(),
                                TansClient.preferences(),
                                TansClient::saveModuleConfig,
                                TansClient.hudProfiles())))
                .bounds(right, top + 80, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Advancements"), button -> {
                    if (client.player != null) {
                        client.setScreen(new AdvancementsScreen(
                                client.player.connection.getAdvancements(), this));
                    }
                })
                .bounds(left, top + 40, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Statistics"), button -> {
                    if (client.player != null) {
                        client.setScreen(new StatsScreen(this, client.player.getStats()));
                    }
                })
                .bounds(right, top + 40, buttonWidth, 28)
                .build());
        Button lanButton = Button.builder(Component.literal("Open to LAN"), button ->
                        client.setScreen(new ShareToLanScreen(this)))
                .bounds(right, top + 120, buttonWidth, 28)
                .build();
        lanButton.active = client.isLocalServer();
        addRenderableWidget(lanButton);
        addRenderableWidget(Button.builder(Component.literal("Theme"), button ->
                        client.setScreen(new ThemeEditorScreen(this)))
                .bounds(left, top + 120, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Save and Quit"), button ->
                        client.disconnectWithProgressScreen())
                .bounds(left, top + 160, buttonWidth * 2 + 16, 28)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                540, 460, "PAUSED", "GAME MENU");
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(null);
    }
}
