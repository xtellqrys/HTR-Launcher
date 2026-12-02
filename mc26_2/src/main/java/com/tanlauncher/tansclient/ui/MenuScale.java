package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

final class MenuScale {
    private static final float FIT_SCALE_X = 0.84f;
    private static final float FIT_SCALE_Y = 0.88f;
    private static final float MAX_PANEL_WIDTH = 1180.0f;
    private static final float MAX_PANEL_HEIGHT = 820.0f;

    private MenuScale() {}

    static float valueX() {
        return TansClient.preferences().menuScale().value().floatValue()
                * Math.min(FIT_SCALE_X, MAX_PANEL_WIDTH
                / Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth()));
    }

    static float valueY() {
        return TansClient.preferences().menuScale().value().floatValue()
                * Math.min(FIT_SCALE_Y, MAX_PANEL_HEIGHT
                / Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight()));
    }

    static void push(GuiGraphicsExtractor graphics, int width, int height) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(width / 2.0f, height / 2.0f);
        graphics.pose().scale(valueX(), valueY());
        graphics.pose().translate(-width / 2.0f, -height / 2.0f);
    }

    static void pop(GuiGraphicsExtractor graphics) {
        graphics.pose().popMatrix();
    }

    static double mapX(double x, int width) {
        return width / 2.0 + (x - width / 2.0) / valueX();
    }

    static double mapY(double y, int height) {
        return height / 2.0 + (y - height / 2.0) / valueY();
    }

    static MouseButtonEvent map(MouseButtonEvent event, int width, int height) {
        return new MouseButtonEvent(mapX(event.x(), width), mapY(event.y(), height), event.buttonInfo());
    }

    static int withAlpha(int rgb, double opacity) {
        int alpha = Math.max(0, Math.min(255, (int) Math.round(opacity * 255.0)));
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }
}
