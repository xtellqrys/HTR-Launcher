package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.modules.hud.MediaPlayerModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule.CursorStyle;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.ui.UiScreenTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenThemeMixin {
    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void htr$themeScreenBackground(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        UiScreenTheme.applyBackground(graphics);
    }

    @Inject(method = "renderPanorama", at = @At("TAIL"))
    private void htr$themePanorama(
            GuiGraphics graphics,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        UiScreenTheme.applyBackground(graphics);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void htr$renderCustomCursor(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        Minecraft client = Minecraft.getInstance();
        MediaPlayerModule media = TansClient.mediaPlayer();
        if (media != null && media.isEnabled() && !(client.screen instanceof HudEditorScreen)) {
            media.render(client, graphics, partialTick,
                    TansClient.preferences().globalHudScale().value().floatValue());
        }
        CursorScrollModule module = CursorScrollModule.instance();
        if (module == null || !module.isEnabled()) {
            return;
        }
        int accent = UiTheme.ACCENT;
        int outline = 0xE6000000;
        CursorStyle style = module.cursorStyle();
        if (style == CursorStyle.CROSSHAIR) {
            graphics.fill(mouseX - 7, mouseY - 1, mouseX + 8, mouseY + 2, outline);
            graphics.fill(mouseX - 6, mouseY, mouseX + 7, mouseY + 1, accent);
            graphics.fill(mouseX - 1, mouseY - 7, mouseX + 2, mouseY + 8, outline);
            graphics.fill(mouseX, mouseY - 6, mouseX + 1, mouseY + 7, accent);
        } else if (style == CursorStyle.DOT) {
            graphics.fill(mouseX - 3, mouseY - 3, mouseX + 4, mouseY + 4, outline);
            graphics.fill(mouseX - 1, mouseY - 1, mouseX + 2, mouseY + 2, accent);
        } else {
            graphics.fill(mouseX, mouseY, mouseX + 3, mouseY + 17, outline);
            graphics.fill(mouseX, mouseY, mouseX + 11, mouseY + 11, outline);
            graphics.fill(mouseX + 2, mouseY + 3, mouseX + 5, mouseY + 13, accent);
            graphics.fill(mouseX + 2, mouseY + 3, mouseX + 8, mouseY + 9, accent);
        }
    }

}
