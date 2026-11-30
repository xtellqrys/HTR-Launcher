package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class SelectionListThemeMixin {
    @Inject(method = "renderListBackground", at = @At("HEAD"), cancellable = true)
    private void htr$renderListPanel(GuiGraphics graphics, CallbackInfo callback) {
        if (!TansClient.preferences().vanillaUiEnabled().value()) {
            return;
        }
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        int left = list.getX();
        int top = list.getY();
        int right = left + list.getWidth();
        int bottom = top + list.getHeight();
        graphics.fill(left, top, right, bottom, UiTheme.SIDEBAR);
        graphics.fill(left, top, right, top + 1, UiTheme.BORDER);
        graphics.fill(left, bottom - 1, right, bottom, UiTheme.BORDER);
        callback.cancel();
    }

}
