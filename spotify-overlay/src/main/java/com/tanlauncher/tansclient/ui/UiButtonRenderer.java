package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphics;

public final class UiButtonRenderer {
    private UiButtonRenderer() {}

    public static int stateColor(int baseColor, boolean enabled, boolean hovered, boolean pressed) {
        int color = enabled ? baseColor : blend(baseColor, UiTheme.TEXT_MUTED, 0.28);
        if (pressed) {
            return opaque(blend(color, UiTheme.PANEL, 0.12));
        }
        return opaque(hovered ? blend(color, UiTheme.TEXT, 0.10) : color);
    }

    public static int neutralStateColor(boolean enabled, boolean hovered, boolean pressed) {
        int color = enabled ? 0xFF555555 : 0xFF3D3D3D;
        if (pressed) {
            return opaque(blend(color, 0xFF000000, 0.12));
        }
        return opaque(hovered ? blend(color, 0xFFFFFFFF, 0.12) : color);
    }

    public static void draw(
            GuiGraphics graphics,
            int left,
            int top,
            int width,
            int height,
            int color,
            int radius
    ) {
        UiShape.rounded(graphics, left, top, left + width, top + height,
                opaque(color), Math.min(radius, height / 2));
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }

    private static int blend(int first, int second, double amount) {
        int alpha = (first >>> 24) & 0xFF;
        int red = (int) (((first >>> 16) & 0xFF) * (1 - amount)
                + ((second >>> 16) & 0xFF) * amount);
        int green = (int) (((first >>> 8) & 0xFF) * (1 - amount)
                + ((second >>> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }
}
