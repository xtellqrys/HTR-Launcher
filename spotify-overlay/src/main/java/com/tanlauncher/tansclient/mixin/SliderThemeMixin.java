package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class SliderThemeMixin {
    @Shadow
    protected double value;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedSlider(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }

        AbstractSliderButton slider = (AbstractSliderButton) (Object) this;
        int left = slider.getX();
        int top = slider.getY();
        int right = left + slider.getWidth();
        int bottom = top + slider.getHeight();
        boolean hovered = slider.isHoveredOrFocused();
        graphics.fill(left, top, right, bottom,
                slider.active ? hovered ? UiTheme.CARD_HOVER : UiTheme.CARD : 0xC0181B22);

        int trackLeft = left + 6;
        int trackRight = right - 6;
        int trackY = bottom - 2;
        int thumbX = trackLeft + (int) Math.round((trackRight - trackLeft) * value);
        graphics.fill(trackLeft, trackY, trackRight, bottom - 1, UiTheme.BORDER);
        graphics.fill(trackLeft, trackY, thumbX, bottom - 1, UiTheme.ACCENT);
        graphics.fill(thumbX - 2, bottom - 6, thumbX + 3, bottom - 1,
                slider.active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED);

        int border = hovered ? UiTheme.ACCENT : UiTheme.BORDER;
        graphics.fill(left, top, right, top + 1, border);
        graphics.fill(left, bottom - 1, right, bottom, border);
        graphics.fill(left, top + 1, left + 1, bottom - 1, border);
        graphics.fill(right - 1, top + 1, right, bottom - 1, border);
        graphics.drawCenteredString(Minecraft.getInstance().font, slider.getMessage(),
                left + slider.getWidth() / 2, top + 4,
                slider.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
        callbackInfo.cancel();
    }
}
