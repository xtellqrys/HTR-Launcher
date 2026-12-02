package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.options.OptionsScreen;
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

    public static void applyBackground(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (MinecraftScreenAdapter.getScreen(client) instanceof ModuleMenuScreen) {
            return;
        }
        if (!UiButtonRenderer.supportsThemedScreenChrome(MinecraftScreenAdapter.getScreen(client))) {
            return;
        }
        boolean htrClientUi = UiButtonRenderer.isHtrClientUi(MinecraftScreenAdapter.getScreen(client));
        boolean optionsScreen = MinecraftScreenAdapter.getScreen(client) instanceof OptionsScreen;
        if (UiButtonRenderer.usesFlatMenuButtons(MinecraftScreenAdapter.getScreen(client))) {
            blurBackgroundIfEnabled(graphics);
            int alpha = (int) Math.round(TansClient.preferences().menuOpacity().value() * 255);
            drawThemeBackground(graphics, 0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha);
            return;
        }
        if (!TansClient.preferences().vanillaUiEnabled().value() && !htrClientUi) {
            return;
        }
        blurBackgroundIfEnabled(graphics);
        double opacity = htrClientUi || optionsScreen
                ? TansClient.preferences().menuOpacity().value()
                : TansClient.preferences().vanillaUiOpacity().value();
        int alpha = (int) Math.round(opacity * 255);
        drawThemeBackground(graphics, 0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha);
    }

    public static void drawThemeBackground(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int alpha
    ) {
        if (TansClient.preferences().animatedBackground().value()) {
            UiShape.animatedThemeGradient(graphics, left, top, right, bottom, alpha);
        } else {
            UiShape.themeGradient(graphics, left, top, right, bottom, alpha);
        }
    }

    private static void blurBackgroundIfEnabled(GuiGraphicsExtractor graphics) {
        if (!UiTheme.BLUR_ENABLED || !TansClient.preferences().vanillaUiBlurEnabled().value()
                || !claimBlurForCurrentFrame()) {
            return;
        }
        try {
            graphics.blurBeforeThisStratum();
        } catch (IllegalStateException error) {
            if (!blurFailureLogged) {
                LOGGER.warn("Screen blur was unavailable for this frame; rendering without blur.", error);
                blurFailureLogged = true;
            }
        }
    }

    private UiScreenTheme() {}
}
