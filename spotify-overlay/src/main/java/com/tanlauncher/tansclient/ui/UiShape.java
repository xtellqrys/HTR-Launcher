package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphics;

public final class UiShape {
    private UiShape() {}

    public static void gradient(
            GuiGraphics graphics,
            int left,
            int top,
            int right,
            int bottom,
            int startColor,
            int endColor,
            int alpha
    ) {
        graphics.fillGradient(
                left,
                top,
                right,
                bottom,
                UiTheme.withAlpha(startColor, alpha),
                UiTheme.withAlpha(endColor, alpha)
        );
    }

    public static void rounded(GuiGraphics graphics, int left, int top, int right, int bottom,
                               int color, int radius) {
        int corner = Math.max(0, Math.min(radius, Math.min(right - left, bottom - top) / 2));
        if (corner == 0) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        graphics.fill(left + corner, top, right - corner, bottom, color);
        graphics.fill(left, top + corner, right, bottom - corner, color);
        for (int row = 0; row < corner; row++) {
            int inset = corner - (int) Math.sqrt(corner * corner - (corner - row) * (corner - row));
            if (inset > 0) {
                graphics.fill(left + inset, top + row, right - inset, top + row + 1, color);
                graphics.fill(left + inset, bottom - row - 1, right - inset, bottom - row, color);
            }
        }
    }
}
