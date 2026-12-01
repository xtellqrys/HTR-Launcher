package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class HtrTitleScreen extends Screen {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/htr-client-logo.png");
    private long openedAtNanos;

    public HtrTitleScreen() {
        super(UiTheme.text("HTR Launcher"));
        WorldLeaveDiagnostics.titleScreenCreation("started");
        WorldLeaveDiagnostics.titleScreenCreation("finished");
    }

    @Override
    protected void init() {
        WorldLeaveDiagnostics.titleScreenCreation("init started");
        openedAtNanos = System.nanoTime();
        Minecraft client = Minecraft.getInstance();
        int contentWidth = Math.max(1, Math.min(320, this.width - 24));
        int left = (this.width - contentWidth) / 2;
        int gap = Math.min(UiTheme.SPACE_1, Math.max(1, this.height / 90));
        int halfWidth = Math.max(1, (contentWidth - gap) / 2);
        int buttonHeight = Math.max(14,
                Math.min(UiTheme.SMALL_CONTROL_HEIGHT, (this.height - 100) / 6));
        int rowsHeight = buttonHeight * 4 + gap * 3;
        int maxFirstY = Math.max(0, this.height - 36 - rowsHeight);
        int logoY = logoY(logoSize());
        int preferredFirstY = Math.max(logoY + logoSize() + gap, this.height / 4 + 40);
        int firstY = Math.max(0, Math.min(preferredFirstY, maxFirstY));

        addRenderableWidget(Button.builder(UiTheme.text("Singleplayer"), button ->
                        client.setScreen(new HtrWorldSelectScreen(this)))
                .bounds(left, firstY, contentWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Multiplayer"), button ->
                        client.setScreen(new HtrMultiplayerScreen(this)))
                .bounds(left, firstY + buttonHeight + gap, contentWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Mods"), button ->
                        ModMenuScreenOpener.open(this))
                .bounds(left, firstY + (buttonHeight + gap) * 2,
                        halfWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Options"), button ->
                        client.setScreen(new OptionsScreen(this, client.options)))
                .bounds(left + halfWidth + gap,
                        firstY + (buttonHeight + gap) * 2, halfWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Quit Game"), button -> client.stop())
                .bounds(left, firstY + (buttonHeight + gap) * 3,
                        contentWidth, buttonHeight)
                .build());

        int iconY = this.height - 30;
        HtrIconButton themeButton = new HtrIconButton(
                this.width / 2 - 32, iconY, 20, UiTheme.text("Theme"),
                IconTexture.Icon.THEME,
                button -> client.setScreen(new ThemeEditorScreen(this))
        );
        themeButton.setTooltip(Tooltip.create(UiTheme.text("Theme")));
        addRenderableWidget(themeButton);
        HtrIconButton skinsButton = new HtrIconButton(
                this.width / 2 + 12, iconY, 20, UiTheme.text("Skins"),
                IconTexture.Icon.SKINS,
                button -> client.setScreen(new SkinCustomizationScreen(this, client.options))
        );
        skinsButton.setTooltip(Tooltip.create(UiTheme.text("Skins")));
        addRenderableWidget(skinsButton);
        HtrIconButton modulesButton = new HtrIconButton(
                this.width / 2 - 10, iconY, 20, UiTheme.text("HTR Client"),
                IconTexture.Icon.MODULES,
                button -> client.setScreen(new ModuleMenuScreen(
                        this, TansClient.modules(), TansClient::saveModuleConfig))
        );
        modulesButton.setTooltip(Tooltip.create(UiTheme.text("HTR Client")));
        addRenderableWidget(modulesButton);
        WorldLeaveDiagnostics.titleScreenCreation("init finished");
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (TansClient.preferences().vanillaUiEnabled().value()) {
            UiShape.gradient(graphics, 0, 0, this.width, this.height,
                    UiTheme.GRADIENT_START, UiTheme.GRADIENT_END, 255);
            return;
        }
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int logoSize = logoSize();
        int logoY = logoY(logoSize);
        graphics.blit(LOGO, this.width / 2 - logoSize / 2, logoY,
                logoSize, logoSize, 0.0F, 0.0F, 1.0F, 1.0F);

        String username = Minecraft.getInstance().getUser() == null
                ? "Offline account"
                : Minecraft.getInstance().getUser().getName();
        int accountMaxWidth = Math.max(1, Math.min(280, this.width - 24));
        String displayUsername = UiText.clamp(this.font, username, Math.max(1, accountMaxWidth - 24));
        int accountWidth = Math.max(Math.min(96, accountMaxWidth),
                Math.min(accountMaxWidth, this.font.width(displayUsername) + 24));
        UiShape.rounded(graphics, 12, 12, 12 + accountWidth, 60,
                UiTheme.SIDEBAR | 0xFF000000, UiTheme.RADIUS_SMALL);
        graphics.drawString(this.font, UiTheme.text("ACCOUNT"), 24, 23, UiTheme.TEXT_MUTED);
        graphics.drawString(this.font, UiTheme.text(displayUsername), 24, 37, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text(SharedConstants.getCurrentVersion().name()),
                12, this.height - 18, UiTheme.TEXT_SECONDARY);

        double progress = UiTheme.REDUCE_MOTION ? 1.0
                : Math.min(1.0, (System.nanoTime() - openedAtNanos)
                        / (UiTheme.MOTION_SLOW_MILLIS * 1_000_000.0));
        int fadeAlpha = (int) Math.round((1.0 - progress) * 180.0);
        if (fadeAlpha > 0) {
            graphics.fill(0, 0, this.width, this.height,
                    UiTheme.withAlpha(UiTheme.GRADIENT_START, fadeAlpha));
        }
    }

    private int logoSize() {
        return Math.max(24, Math.min(72,
                Math.min(Math.max(24, this.width - 32), Math.max(24, this.height / 6))));
    }

    private int logoY(int logoSize) {
        return Math.max(8, this.height / 4 - logoSize - UiTheme.SPACE_2);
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
