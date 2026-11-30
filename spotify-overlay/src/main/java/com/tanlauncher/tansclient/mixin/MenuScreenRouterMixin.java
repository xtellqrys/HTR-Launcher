package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.HtrMultiplayerScreen;
import com.tanlauncher.tansclient.ui.HtrOptionsScreen;
import com.tanlauncher.tansclient.ui.HtrPauseScreen;
import com.tanlauncher.tansclient.ui.HtrTitleScreen;
import com.tanlauncher.tansclient.ui.HtrWorldSelectScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Minecraft.class)
public abstract class MenuScreenRouterMixin {
    @ModifyVariable(
            method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Screen htr$useCustomMenuScreens(Screen requestedScreen) {
        if (requestedScreen == null
                || requestedScreen instanceof HtrTitleScreen
                || requestedScreen instanceof HtrPauseScreen
                || requestedScreen instanceof HtrOptionsScreen
                || requestedScreen instanceof HtrWorldSelectScreen
                || requestedScreen instanceof HtrMultiplayerScreen) {
            return requestedScreen;
        }

        Minecraft client = (Minecraft) (Object) this;
        Screen parent = client.screen;
        if (requestedScreen instanceof TitleScreen) {
            return new HtrTitleScreen();
        }
        if (requestedScreen instanceof PauseScreen pauseScreen) {
            if (pauseScreen.showsPauseMenu()
                    && TansClient.preferences().vanillaPauseLayout().value()) {
                return requestedScreen;
            }
            return pauseScreen.showsPauseMenu() ? new HtrPauseScreen() : requestedScreen;
        }
        if (requestedScreen instanceof OptionsScreen) {
            if (TansClient.preferences().vanillaOptionsLayout().value()) {
                return requestedScreen;
            }
            return new HtrOptionsScreen(parent);
        }
        if (requestedScreen instanceof SelectWorldScreen) {
            return new HtrWorldSelectScreen(parent);
        }
        if (requestedScreen instanceof JoinMultiplayerScreen) {
            return new HtrMultiplayerScreen(parent);
        }
        return requestedScreen;
    }
}
