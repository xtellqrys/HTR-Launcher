package com.tanlauncher.tansclient.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;

public final class ClientPreferences {
    private final BooleanSetting hudEditMode = new BooleanSetting("hud-edit-mode", "HUD edit mode", "", false);
    private final BooleanSetting moduleSortByCategory = new BooleanSetting(
            "module-sort-by-category", "Sort modules by category", "", false);
    private final BooleanSetting serverCompatibleMode = new BooleanSetting(
            "server-compatible-mode", "Server-compatible mode",
            "Blocks optional client features that may violate server rules.", true);
    private final BooleanSetting vanillaUiEnabled = new BooleanSetting(
            "vanilla-ui-enabled",
            "Use vanilla look",
            "Use Minecraft's native menu colors and control style.",
            true
    );
    private final BooleanSetting vanillaUiBlurEnabled = new BooleanSetting(
            "vanilla-ui-blur-enabled",
            "Blur menu backgrounds",
            "Use Minecraft's menu background blur when the screen theme is enabled.",
            false
    );
    private final BooleanSetting vanillaUiTextShadow = new BooleanSetting(
            "vanilla-ui-text-shadow",
            "Screen text shadow",
            "Show shadows behind text while a Minecraft screen is open.",
            false
    );
    private final BooleanSetting htrLoadingScreen = new BooleanSetting(
            "htr-loading-screen",
            "HTR loading screen",
            "Use the compact HTR loading overlay while Minecraft reloads resources.",
            true
    );
    private final BooleanSetting useLauncherTheme = new BooleanSetting(
            "use-launcher-theme",
            "Use launcher theme",
            "Use the colors and gradient supplied by HTR Launcher.",
            true
    );
    private final BooleanSetting animatedBackground = new BooleanSetting(
            "animated-background",
            "Animated background",
            "Animate the launcher theme gradient across menu screens.",
            true
    );
    private final NumberSetting vanillaUiOpacity = new NumberSetting(
            "vanilla-ui-opacity",
            "Menu tint opacity",
            "Controls the HTR color overlay on Minecraft menu backgrounds.",
            0.32,
            0.10,
            0.80,
            0.05
    );
    private final NumberSetting vanillaUiTextScale = new NumberSetting(
            "vanilla-ui-text-scale",
            "Menu text scale",
            "Scales text while Minecraft menus are open.",
            1.0,
            0.85,
            1.25,
            0.05
    );
    private final NumberSetting globalHudScale = new NumberSetting(
            "global-hud-scale",
            "Global HUD scale",
            "",
            1.0,
            0.5,
            2.0,
            0.1
    );
    private final NumberSetting menuScale = new NumberSetting(
            "menu-scale",
            "Menu scale",
            "Scales HTR Client and its controls.",
            1.0,
            0.75,
            1.0,
            0.05
    );
    private final NumberSetting menuOpacity = new NumberSetting(
            "menu-opacity",
            "Menu opacity",
            "Controls how much the in-game world shows through HTR Client.",
            0.65,
            0.35,
            0.85,
            0.05
    );
    private final ColorSetting themeColor = new ColorSetting(
            "theme-color",
            "Theme color",
            "",
            ThemeRegistry.preset("purple").accent()
    );

    public BooleanSetting hudEditMode() {
        return hudEditMode;
    }

    public BooleanSetting moduleSortByCategory() {
        return moduleSortByCategory;
    }

    public BooleanSetting serverCompatibleMode() {
        return serverCompatibleMode;
    }

    public BooleanSetting vanillaUiEnabled() {
        return vanillaUiEnabled;
    }

    public BooleanSetting vanillaUiBlurEnabled() {
        return vanillaUiBlurEnabled;
    }

    public BooleanSetting vanillaUiTextShadow() {
        return vanillaUiTextShadow;
    }

    public BooleanSetting htrLoadingScreen() {
        return htrLoadingScreen;
    }

    public BooleanSetting useLauncherTheme() {
        return useLauncherTheme;
    }

    public BooleanSetting animatedBackground() {
        return animatedBackground;
    }

    public NumberSetting vanillaUiOpacity() {
        return vanillaUiOpacity;
    }

    public NumberSetting vanillaUiTextScale() {
        return vanillaUiTextScale;
    }

    public NumberSetting globalHudScale() {
        return globalHudScale;
    }

    public NumberSetting menuScale() {
        return menuScale;
    }

    public NumberSetting menuOpacity() {
        return menuOpacity;
    }

    public ColorSetting themeColor() {
        return themeColor;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.add("hudEditMode", hudEditMode.toJson());
        json.add("moduleSortByCategory", moduleSortByCategory.toJson());
        json.add("serverCompatibleMode", serverCompatibleMode.toJson());
        json.add("vanillaUiEnabled", vanillaUiEnabled.toJson());
        json.add("vanillaUiBlurEnabled", vanillaUiBlurEnabled.toJson());
        json.add("vanillaUiTextShadow", vanillaUiTextShadow.toJson());
        json.add("htrLoadingScreen", htrLoadingScreen.toJson());
        json.add("useLauncherTheme", useLauncherTheme.toJson());
        json.add("animatedBackground", animatedBackground.toJson());
        json.add("vanillaUiOpacity", vanillaUiOpacity.toJson());
        json.add("vanillaUiTextScale", vanillaUiTextScale.toJson());
        json.add("globalHudScale", globalHudScale.toJson());
        json.add("menuScale", menuScale.toJson());
        json.add("menuOpacity", menuOpacity.toJson());
        json.add("themeColor", themeColor.toJson());
        return json;
    }

    public void loadJson(JsonElement json) {
        if (!json.isJsonObject()) {
            throw new IllegalArgumentException("Expected a client preferences object.");
        }
        JsonObject object = json.getAsJsonObject();
        loadIfPresent(object, "hudEditMode", hudEditMode);
        loadIfPresent(object, "moduleSortByCategory", moduleSortByCategory);
        loadIfPresent(object, "serverCompatibleMode", serverCompatibleMode);
        loadIfPresent(object, "vanillaUiEnabled", vanillaUiEnabled);
        loadIfPresent(object, "vanillaUiBlurEnabled", vanillaUiBlurEnabled);
        loadIfPresent(object, "vanillaUiTextShadow", vanillaUiTextShadow);
        loadIfPresent(object, "htrLoadingScreen", htrLoadingScreen);
        loadIfPresent(object, "useLauncherTheme", useLauncherTheme);
        loadIfPresent(object, "animatedBackground", animatedBackground);
        loadIfPresent(object, "vanillaUiOpacity", vanillaUiOpacity);
        loadIfPresent(object, "vanillaUiTextScale", vanillaUiTextScale);
        loadIfPresent(object, "globalHudScale", globalHudScale);
        loadIfPresent(object, "menuScale", menuScale);
        loadIfPresent(object, "menuOpacity", menuOpacity);
        loadIfPresent(object, "themeColor", themeColor);
    }

    public void reset() {
        hudEditMode.reset();
        moduleSortByCategory.reset();
        serverCompatibleMode.reset();
        vanillaUiEnabled.reset();
        vanillaUiBlurEnabled.reset();
        vanillaUiTextShadow.reset();
        htrLoadingScreen.reset();
        useLauncherTheme.reset();
        animatedBackground.reset();
        vanillaUiOpacity.reset();
        vanillaUiTextScale.reset();
        globalHudScale.reset();
        menuScale.reset();
        menuOpacity.reset();
        themeColor.reset();
    }

    private static void loadIfPresent(JsonObject object, String key, com.tanlauncher.tansclient.setting.Setting<?> setting) {
        JsonElement value = object.get(key);
        if (value != null) {
            setting.loadJson(value);
        }
    }
}
