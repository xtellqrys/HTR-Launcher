package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class TextFieldThemeMixin {
    @Inject(method = "renderWidget", at = @At("TAIL"))
    private void htr$themeTextField(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }
        EditBox textField = (EditBox) (Object) this;
        int left = textField.getX();
        int top = textField.getY();
        int right = left + textField.getWidth();
        int bottom = top + textField.getHeight();
        int border = textField.isFocused() ? UiTheme.ACCENT : UiTheme.BORDER;
        graphics.fill(left, top, right, top + 1, border);
        graphics.fill(left, bottom - 1, right, bottom, border);
        graphics.fill(left, top + 1, left + 1, bottom - 1, border);
        graphics.fill(right - 1, top + 1, right, bottom - 1, border);
    }
}
