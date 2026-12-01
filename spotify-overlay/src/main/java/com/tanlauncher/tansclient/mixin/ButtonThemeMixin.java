package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.ThemedButtonContent;
import com.tanlauncher.tansclient.ui.InstalledModsScreen;
import com.tanlauncher.tansclient.ui.HtrOptionsScreen;
import com.tanlauncher.tansclient.ui.UiPreferencesScreen;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.LockIconButton;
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
        AbstractButton button = (AbstractButton) (Object) this;
        if (button instanceof LockIconButton) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        boolean neutralBrowser = client.screen instanceof InstalledModsScreen;
        boolean htrSettings = client.screen instanceof HtrOptionsScreen
                || client.screen instanceof UiPreferencesScreen;
        boolean themed = TansClient.preferences().vanillaUiEnabled().value() || htrSettings;
        if (!neutralBrowser && !themed && !(button instanceof ThemedButtonContent)) {
            return;
        }
        int left = button.getX();
        int top = button.getY();
        if (themed || neutralBrowser) {
            boolean pressed = button.isHovered()
                    && client.mouseHandler.isLeftPressed();
            int fill = neutralBrowser
                    ? UiButtonRenderer.neutralStateColor(button.active, button.isHoveredOrFocused(), pressed)
                    : UiButtonRenderer.stateColor(
                            UiTheme.CARD,
                            button.active,
                            button.isHoveredOrFocused(),
                            pressed
                    );
            UiButtonRenderer.draw(
                    graphics,
                    left,
                    top,
                    button.getWidth(),
                    button.getHeight(),
                    fill,
                    neutralBrowser ? 4 : UiTheme.RADIUS_SMALL
            );
        }
        if (button instanceof ThemedButtonContent content) {
            content.renderThemedContent(graphics, mouseX, mouseY, partialTick);
        } else {
            int labelColor = neutralBrowser
                    ? (button.active ? 0xFFFFFFFF : 0xFFAAAAAA)
                    : (button.active ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
            graphics.drawCenteredString(client.font,
                    neutralBrowser ? button.getMessage() : UiTheme.text(button.getMessage()),
                    left + button.getWidth() / 2, top + (button.getHeight() - 8) / 2, labelColor);
        }
        callbackInfo.cancel();
    }
}
