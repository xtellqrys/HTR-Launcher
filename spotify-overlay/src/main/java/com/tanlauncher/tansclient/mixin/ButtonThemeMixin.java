package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class ButtonThemeMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedButton(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }

        AbstractButton button = (AbstractButton) (Object) this;
        int left = button.getX();
        int top = button.getY();
        int right = left + button.getWidth();
        int bottom = top + button.getHeight();
        boolean hovered = button.isHoveredOrFocused();
        int fill = !button.active
                ? 0xC0181B22
                : hovered ? UiTheme.CARD_HOVER : UiTheme.CARD;
        int border = hovered ? UiTheme.ACCENT : UiTheme.BORDER;
        UiShape.rounded(graphics, left, top, right, bottom, border, UiTheme.RADIUS_SMALL);
        UiShape.rounded(
                graphics,
                left + 1,
                top + 1,
                right - 1,
                bottom - 1,
                fill,
                Math.max(0, UiTheme.RADIUS_SMALL - 1)
        );
        int labelColor = button.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED;
        graphics.drawCenteredString(Minecraft.getInstance().font,
                button.getMessage().copy().withStyle(style -> style.withFont(UiTheme.FONT)),
                left + button.getWidth() / 2, top + (button.getHeight() - 8) / 2, labelColor);
        callbackInfo.cancel();
    }
}
