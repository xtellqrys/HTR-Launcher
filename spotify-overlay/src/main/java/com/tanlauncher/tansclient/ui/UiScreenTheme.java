package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.gui.GuiGraphics;

public final class UiScreenTheme {
    public static void applyBackground(GuiGraphics graphics) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }
        if (UiTheme.BLUR_ENABLED && TansClient.preferences().vanillaUiBlurEnabled().value()) {
            graphics.blurBeforeThisStratum();
        }
        int alpha = (int) Math.round(TansClient.preferences().vanillaUiOpacity().value() * 255);
        UiShape.gradient(
                graphics,
                0,
                0,
                graphics.guiWidth(),
                graphics.guiHeight(),
                UiTheme.GRADIENT_START,
                UiTheme.GRADIENT_END,
                alpha
        );
    }

    private UiScreenTheme() {}
}
