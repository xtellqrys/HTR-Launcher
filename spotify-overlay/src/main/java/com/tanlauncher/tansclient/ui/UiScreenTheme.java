package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.gui.GuiGraphics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class UiScreenTheme {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static long renderFrame;
    private static long blurredFrame = -1;
    private static boolean blurFailureLogged;

    public static void beginFrame() {
        renderFrame++;
    }

    static boolean claimBlurForCurrentFrame() {
        if (blurredFrame == renderFrame) {
            return false;
        }
        blurredFrame = renderFrame;
        return true;
    }

    public static void applyBackground(GuiGraphics graphics) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }
        if (UiTheme.BLUR_ENABLED && TansClient.preferences().vanillaUiBlurEnabled().value()
                && claimBlurForCurrentFrame()) {
            try {
                graphics.blurBeforeThisStratum();
            } catch (IllegalStateException error) {
                if (!blurFailureLogged) {
                    LOGGER.warn("Screen blur was unavailable for this frame; rendering without blur.", error);
                    blurFailureLogged = true;
                }
            }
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
