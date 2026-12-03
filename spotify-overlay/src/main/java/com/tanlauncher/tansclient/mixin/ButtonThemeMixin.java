package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.ThemedButtonContent;
import com.tanlauncher.tansclient.ui.IconTexture;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class ButtonThemeMixin {
    @Shadow
    protected abstract void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedButton(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        AbstractButton button = (AbstractButton) (Object) this;
        Minecraft client = Minecraft.getInstance();
        if (!htr$shouldUseThemedRenderer(button, client)) {
            return;
        }
        float hover = UiButtonRenderer.hoverProgress(button, mouseX, mouseY);
        boolean pressed = UiButtonRenderer.isPressed(button);
        UiButtonRenderer.drawInteractiveButton(graphics, button, hover, pressed);
        if (button instanceof ThemedButtonContent content) {
            content.renderThemedContent(graphics, mouseX, mouseY, partialTick);
        } else {
            renderContents(graphics, mouseX, mouseY, partialTick);
            IconTexture.Icon icon = UiActionButtons.iconFor(button.getMessage().getString());
            if (icon != null && button.getWidth() >= 40) {
                IconTexture.drawIcon(graphics, icon, button.getX() + 12,
                        button.getY() + button.getHeight() / 2, Math.min(12, button.getHeight() - 6));
                UiButtonRenderer.drawWidgetLabel(graphics, button, button.getMessage(),
                        button.getX() + button.getWidth() / 2 + 6,
                        button.getY() + button.getHeight() / 2,
                        Math.max(1, button.getWidth() - 28), true);
            } else {
                UiButtonRenderer.drawButtonLabel(graphics, button);
            }
        }
        callbackInfo.cancel();
    }

    @Redirect(
            method = "renderDefaultLabel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/AbstractButton;getMessage()"
                            + "Lnet/minecraft/network/chat/Component;"
            )
    )
    private Component htr$suppressDefaultButtonLabel(AbstractButton button) {
        Minecraft client = Minecraft.getInstance();
        return htr$shouldUseThemedRenderer(button, client)
                ? Component.empty()
                : button.getMessage();
    }

    private static boolean htr$shouldUseThemedRenderer(AbstractButton button, Minecraft client) {
        return button instanceof ThemedButtonContent
                || button.getClass().getPackageName().startsWith("net.minecraft.")
                && UiButtonRenderer.isButtonStyleTarget(client.screen);
    }
}
