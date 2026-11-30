package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.ZoomModule;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererZoomMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void htr$applyZoom(
            Camera camera,
            float partialTick,
            boolean useFovSetting,
            CallbackInfoReturnable<Float> callback
    ) {
        ZoomModule module = ZoomModule.instance();
        if (module != null && module.isEnabled()) {
            callback.setReturnValue(Math.max(1.0f, callback.getReturnValue() / module.multiplier()));
        }
    }
}
