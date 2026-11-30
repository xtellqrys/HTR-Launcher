package com.tanlauncher.spotify;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class TansSpotifyClient {
    private static boolean shortcutDown;

    private TansSpotifyClient() {}

    public static void onClientTick(Minecraft client) {
        long window = client.getWindow().handle();
        boolean down = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS
                && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_S) == GLFW.GLFW_PRESS;
        if (down && !shortcutDown && client.screen == null && hasBridgeSettings()) {
            client.setScreen(new SpotifyScreen());
        }
        shortcutDown = down;
    }

    private static boolean hasBridgeSettings() {
        return System.getProperty("tanslauncher.spotify.port") != null
                && System.getProperty("tanslauncher.spotify.token") != null;
    }
}
