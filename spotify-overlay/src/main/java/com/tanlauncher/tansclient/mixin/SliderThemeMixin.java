package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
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
        int bottom = top + slider.getHeight();
        boolean pressed = slider.isHovered()
                && Minecraft.getInstance().mouseHandler.isLeftPressed();
        int fill = UiButtonRenderer.stateColor(
                UiTheme.CARD,
                slider.active,
                slider.isHoveredOrFocused(),
                pressed
        );
        UiButtonRenderer.draw(
                graphics,
                left,
                top,
                slider.getWidth(),
                slider.getHeight(),
                fill,
                UiTheme.RADIUS_SMALL
        );

        int trackLeft = left + 6;
        int trackRight = left + slider.getWidth() - 6;
        int trackY = bottom - 2;
        int thumbX = trackLeft + (int) Math.round((trackRight - trackLeft) * value);
        graphics.fill(trackLeft, trackY, trackRight, bottom - 1, UiTheme.SIDEBAR);
        graphics.fill(trackLeft, trackY, thumbX, bottom - 1,
                slider.active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED);
        graphics.fill(thumbX - 2, bottom - 6, thumbX + 3, bottom - 1,
                slider.active ? UiTheme.ACCENT : UiTheme.TEXT_MUTED);

        graphics.drawCenteredString(Minecraft.getInstance().font, UiTheme.text(slider.getMessage()),
                left + slider.getWidth() / 2, top + 4,
                slider.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
        callbackInfo.cancel();
    }
}
