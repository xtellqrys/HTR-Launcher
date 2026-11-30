package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({WorldSelectionList.class, ServerSelectionList.class})
public abstract class SelectionListRowWidthMixin {
    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void htr$usePanelWidthForEntries(CallbackInfoReturnable<Integer> callback) {
        if (TansClient.preferences().vanillaUiEnabled().value()) {
            AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
            callback.setReturnValue(Math.max(240, list.getWidth() - 16));
        }
    }
}
