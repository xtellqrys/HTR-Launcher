package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.Identifier;

public final class HtrScreenChrome {
    private static final Identifier WATERMARK = Identifier.fromNamespaceAndPath(
            "tansclient",
            "textures/gui/htr-watermark.png"
    );

    public record Panel(int left, int top, int width, int height) {}

    public static Panel draw(
            GuiGraphics graphics,
            Font font,
            int screenWidth,
            int screenHeight,
            int panelWidth,
            int panelHeight,
            String title,
            String subtitle
    ) {
        Panel panel = layout(screenWidth, screenHeight, panelWidth, panelHeight);
        int left = panel.left();
        int top = panel.top();
        int width = panel.width();
        int height = panel.height();
        UiShape.gradient(
                graphics, 0, 0, screenWidth, screenHeight,
                UiTheme.GRADIENT_START, UiTheme.GRADIENT_END, 255
        );
        UiShape.rounded(graphics, left - 1, top - 1, left + width + 1, top + height + 1,
                UiTheme.BORDER, UiTheme.RADIUS_LARGE);
        UiShape.rounded(graphics, left, top, left + width, top + height,
                UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        UiShape.rounded(graphics, left, top, left + width, top + 66,
                UiTheme.HEADER, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        int watermarkSize = Math.min(152, Math.max(96, width / 6));
        graphics.blit(
                WATERMARK,
                left + width - watermarkSize - 30,
                top + height - watermarkSize - 28,
                watermarkSize,
                watermarkSize,
                0.0F,
                0.0F,
                1.0F,
                1.0F
        );
        graphics.fill(left + 16, top + 64, left + width - 16, top + 65, UiTheme.ACCENT);
        graphics.drawString(font, UiTheme.text(title), left + 24, top + 20, UiTheme.TEXT);
        graphics.drawString(font, UiTheme.text(subtitle), left + 24, top + 40, UiTheme.TEXT_SECONDARY);
        return panel;
    }

    public static Panel layout(int screenWidth, int screenHeight, int panelWidth, int panelHeight) {
        int width = Math.min(panelWidth, screenWidth - 24);
        int height = Math.min(panelHeight, screenHeight - 24);
        int left = (screenWidth - width) / 2;
        int top = (screenHeight - height) / 2;
        return new Panel(left, top, width, height);
    }

    private HtrScreenChrome() {}
}
