package com.tanlauncher.tansclient.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleConfigTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void savesAndRestoresModuleStateAndSettings() throws IOException {
        Path path = temporaryDirectory.resolve("config").resolve("modules.json");
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        module.setEnabled(true);
        module.showAverage.setValue(true);
        module.scale.setValue(1.5);
        module.moveTo(32, 48);
        module.setScale(1.2f);

        ModuleConfig.save(path, manager);
        module.setEnabled(false);
        module.showAverage.setValue(false);
        module.scale.setValue(1.0);
        module.moveTo(8, 8);
        module.setScale(1.0f);

        assertTrue(ModuleConfig.load(path, manager, LoggerFactory.getLogger("module-config-test")));
        assertTrue(module.isEnabled());
        assertTrue(module.showAverage.value());
        assertEquals(1.5, module.scale.value());
        assertEquals(32, module.x());
        assertEquals(48, module.y());
        assertEquals(1.2f, module.scale());
    }

    @Test
    void missingConfigLeavesDefaultsUntouched() throws IOException {
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);

        assertFalse(ModuleConfig.load(
                temporaryDirectory.resolve("missing.json"),
                manager,
                LoggerFactory.getLogger("module-config-test")
        ));
        assertFalse(module.isEnabled());
        assertFalse(module.showAverage.value());
    }

    @Test
    void savesAndRestoresClientPreferences() throws IOException {
        Path path = temporaryDirectory.resolve("preferences.json");
        ModuleManager manager = new ModuleManager();
        ClientPreferences preferences = new ClientPreferences();
        preferences.globalHudScale().setValue(1.4);
        preferences.moduleSortByCategory().setValue(true);
        preferences.serverCompatibleMode().setValue(false);
        preferences.menuScale().setValue(0.85);
        preferences.menuOpacity().setValue(0.75);
        preferences.themeColor().setValue(0xFF123456);
        preferences.hudEditMode().setValue(true);
        preferences.vanillaUiEnabled().setValue(false);
        preferences.vanillaUiBlurEnabled().setValue(true);
        preferences.vanillaUiTextShadow().setValue(true);
        preferences.htrLoadingScreen().setValue(false);
        preferences.vanillaUiOpacity().setValue(0.55);
        preferences.vanillaUiTextScale().setValue(1.15);

        ModuleConfig.save(path, manager, preferences);
        JsonObject savedConfig = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        JsonObject savedPreferences = savedConfig.getAsJsonObject("preferences");
        savedPreferences.addProperty("vanillaOptionsLayout", false);
        savedPreferences.addProperty("vanillaPauseLayout", false);
        Files.writeString(path, savedConfig.toString());
        preferences.reset();
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("module-config-test")));

        assertEquals(1.4, preferences.globalHudScale().value());
        assertTrue(preferences.moduleSortByCategory().value());
        assertFalse(preferences.serverCompatibleMode().value());
        assertEquals(0.85, preferences.menuScale().value());
        assertEquals(0.75, preferences.menuOpacity().value());
        assertEquals(0xFF123456, preferences.themeColor().value());
        assertTrue(preferences.hudEditMode().value());
        assertFalse(preferences.vanillaUiEnabled().value());
        assertTrue(preferences.vanillaUiBlurEnabled().value());
        assertTrue(preferences.vanillaUiTextShadow().value());
        assertFalse(preferences.htrLoadingScreen().value());
        assertEquals(0.55, preferences.vanillaUiOpacity().value());
        assertEquals(1.15, preferences.vanillaUiTextScale().value());
    }

    private static final class TestModule extends HudModule {
        private final BooleanSetting showAverage = addSetting(
                new BooleanSetting("show-average", "Show average", "", false)
        );
        private final NumberSetting scale = addSetting(
                new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1)
        );

        private TestModule() {
            super("fps", "FPS", "Shows the current frame rate.", false);
        }

        @Override
        protected int contentWidth(net.minecraft.client.Minecraft client) {
            return 20;
        }

        @Override
        protected int contentHeight(net.minecraft.client.Minecraft client) {
            return 10;
        }

        @Override
        protected void renderContent(
                net.minecraft.client.Minecraft client,
                net.minecraft.client.gui.GuiGraphics graphics,
                float tickDelta
        ) {
        }
    }
}
