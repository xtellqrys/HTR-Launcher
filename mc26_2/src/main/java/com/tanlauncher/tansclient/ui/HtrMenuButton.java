package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;

import java.util.function.Supplier;

public final class HtrMenuButton extends Button implements ThemedButtonContent {
    private final IconTexture.Icon icon;
    private final boolean compact;
    private final boolean accountChip;
    private final boolean showIcon;
    private final Supplier<PlayerSkin> playerSkin;

    public HtrMenuButton(
            int x,
            int y,
            int width,
            int height,
            Component label,
            IconTexture.Icon icon,
            boolean compact,
            OnPress onPress
    ) {
        this(x, y, width, height, label, icon, compact, false, true, onPress);
    }

    public HtrMenuButton(
            int x,
            int y,
            int width,
            int height,
            Component label,
            IconTexture.Icon icon,
            boolean compact,
            boolean accountChip,
            OnPress onPress
    ) {
        this(x, y, width, height, label, icon, compact, accountChip, true, null, onPress);
    }

    public HtrMenuButton(
            int x,
            int y,
            int width,
            int height,
            Component label,
            IconTexture.Icon icon,
            boolean compact,
            boolean accountChip,
            boolean showIcon,
            OnPress onPress
    ) {
        this(x, y, width, height, label, icon, compact, accountChip, showIcon, null, onPress);
    }

    public HtrMenuButton(
            int x,
            int y,
            int width,
            int height,
            Component label,
            IconTexture.Icon icon,
            boolean compact,
            boolean accountChip,
            boolean showIcon,
            Supplier<PlayerSkin> playerSkin,
            OnPress onPress
    ) {
        super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        this.icon = icon;
        this.compact = compact;
        this.accountChip = accountChip;
        this.showIcon = showIcon;
        this.playerSkin = playerSkin;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        renderThemedContent(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderThemedContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (accountChip) {
            renderAccountChip(graphics);
            return;
        }
        if (showIcon) {
            int iconSize = compact ? Math.min(20, height - 8) : 14;
            int iconX = compact ? getX() + width / 2 : getX() + 24;
            IconTexture.drawIcon(graphics, icon, iconX, getY() + height / 2, iconSize,
                    compact ? UiTheme.TEXT : UiTheme.ACCENT);
        }
        if (!compact) {
            UiButtonRenderer.drawWidgetLabel(graphics, this, getMessage(),
                    getX() + width / 2 + (showIcon ? 8 : 0), getY() + height / 2,
                    Math.max(1, width - 16), true);
        }
    }

    @Override
    public boolean circularButton() {
        return compact && width == height;
    }

    private void renderAccountChip(GuiGraphicsExtractor graphics) {
        int centerY = getY() + height / 2;
        int skinSize = Math.min(12, height - 8);
        int skinX = getX() + 7;
        int skinY = centerY - skinSize / 2;
        if (playerSkin != null) {
            Identifier texture = playerSkin.get().body().texturePath();
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, skinX, skinY,
                    8, 8, skinSize, skinSize, 64, 64);
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, skinX, skinY,
                    40, 8, skinSize, skinSize, 64, 64);
        } else {
            IconTexture.drawIcon(graphics, icon, skinX + skinSize / 2, centerY, skinSize);
        }

        int textX = skinX + skinSize + 5;
        int maxNameWidth = Math.max(1, getX() + width - textX - 12);
        UiButtonRenderer.drawWidgetLabel(graphics, this, getMessage(),
                textX, centerY, maxNameWidth, false);
    }
}
