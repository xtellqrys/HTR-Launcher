package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class HtrTitleScreen extends Screen {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/htr-client-logo.png");
    private HtrScreenChrome.Panel panel;
    private long openedAtNanos;

    public HtrTitleScreen() {
        super(Component.literal("HTR Launcher"));
    }

    @Override
    protected void init() {
        openedAtNanos = System.nanoTime();
        panel = HtrScreenChrome.layout(this.width, this.height, 560, 500);
        int contentWidth = Math.min(360, panel.width() - 48);
        int left = panel.left() + (panel.width() - contentWidth) / 2;
        int firstY = panel.top() + 158;
        addRenderableWidget(Button.builder(Component.literal("Singleplayer"), button ->
                        Minecraft.getInstance().setScreen(new HtrWorldSelectScreen(this)))
                .bounds(left, firstY, contentWidth, 34)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Multiplayer"), button ->
                        Minecraft.getInstance().setScreen(new HtrMultiplayerScreen(this)))
                .bounds(left, firstY + 42, contentWidth, 34)
                .build());
        int halfWidth = (contentWidth - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal("Mods"), button ->
                        Minecraft.getInstance().setScreen(new ModuleMenuScreen(
                                this, TansClient.modules(), TansClient::saveModuleConfig)))
                .bounds(left, firstY + 88, halfWidth, 30)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Settings"), button ->
                        Minecraft.getInstance().setScreen(new HtrOptionsScreen(this)))
                .bounds(left + halfWidth + 8, firstY + 88, halfWidth, 30)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Quit game"), button ->
                        Minecraft.getInstance().stop())
                .bounds(left, firstY + 128, contentWidth, 28)
                .build());

        int footerWidth = Math.min(520, panel.width() - 40);
        int footerLeft = panel.left() + (panel.width() - footerWidth) / 2;
        int footerGap = 4;
        int footerButtonWidth = (footerWidth - footerGap * 3) / 4;
        addRenderableWidget(Button.builder(Component.literal("Mods"), button ->
                        Minecraft.getInstance().setScreen(new ModuleMenuScreen(
                                this, TansClient.modules(), TansClient::saveModuleConfig)))
                .bounds(footerLeft, panel.top() + panel.height() - 40, footerButtonWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Settings"), button ->
                        Minecraft.getInstance().setScreen(new HtrOptionsScreen(this)))
                .bounds(footerLeft + footerButtonWidth + footerGap,
                        panel.top() + panel.height() - 40, footerButtonWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(footerLeft + (footerButtonWidth + footerGap) * 2,
                        panel.top() + panel.height() - 40, footerButtonWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Skins"), button -> {
                    Minecraft client = Minecraft.getInstance();
                    client.setScreen(new SkinCustomizationScreen(this, client.options));
                })
                .bounds(footerLeft + (footerButtonWidth + footerGap) * 3,
                        panel.top() + panel.height() - 40, footerButtonWidth, 22)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        panel = HtrScreenChrome.draw(graphics, this.font, this.width, this.height, 560, 500,
                "HTR", "MINECRAFT CLIENT");
        int logoSize = 76;
        graphics.blit(LOGO, this.width / 2 - logoSize / 2, panel.top() + 72,
                logoSize, logoSize, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        double progress = Math.min(1.0, (System.nanoTime() - openedAtNanos) / 280_000_000.0);
        int fadeAlpha = (int) Math.round((1.0 - progress) * 180.0);
        if (fadeAlpha > 0) {
            graphics.fill(0, 0, width, height, fadeAlpha << 24);
        }
        String username = Minecraft.getInstance().getUser() == null
                ? "Offline account"
                : Minecraft.getInstance().getUser().getName();
        UiShape.rounded(graphics, 16, 16, 176, 44, UiTheme.BORDER, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, 17, 17, 175, 43, UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_SMALL - 1));
        graphics.drawString(font, "ACCOUNT", 26, 22, UiTheme.TEXT_MUTED);
        graphics.drawString(font, UiText.clamp(font, username, 140), 26, 32, UiTheme.TEXT);
        graphics.drawString(font, SharedConstants.getCurrentVersion().name(),
                16, height - 18, UiTheme.TEXT_SECONDARY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
