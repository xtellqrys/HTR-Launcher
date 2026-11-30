package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudProfileStoreTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsAndRestoresProfileModuleSettingsAndLayout() throws IOException {
        Path path = temporaryDirectory.resolve("hud-profiles.json");
        ModuleManager manager = new ModuleManager();
        TestHudModule module = new TestHudModule("fps");
        manager.register(module);
        module.setEnabled(true);
        module.showAverage.setValue(true);
        module.setAnchor(HudModule.Anchor.BOTTOM_RIGHT);
        module.setLayout(32, 48, 1.5f);

        HudProfileStore store = HudProfileStore.load(path, manager, LoggerFactory.getLogger("hud-profile-test"));
        store.create("Combat");
        module.setEnabled(false);
        module.showAverage.setValue(false);
        module.setAnchor(HudModule.Anchor.TOP_LEFT);
        module.setLayout(8, 8, 1.0f);
        store.save();

        ModuleManager restoredManager = new ModuleManager();
        TestHudModule restoredModule = new TestHudModule("fps");
        restoredManager.register(restoredModule);
        HudProfileStore restoredStore = HudProfileStore.load(
                path, restoredManager, LoggerFactory.getLogger("hud-profile-test"));

        assertEquals("Combat", restoredStore.activeProfile());
        assertFalse(restoredModule.isEnabled());
        assertFalse(restoredModule.showAverage.value());
        assertEquals(HudModule.Anchor.TOP_LEFT, restoredModule.anchor());
        assertEquals(8, restoredModule.x());
        assertEquals(8, restoredModule.y());
        assertEquals(1.0f, restoredModule.scale());

        restoredStore.select("Default");
        assertTrue(restoredModule.isEnabled());
        assertTrue(restoredModule.showAverage.value());
        assertEquals(HudModule.Anchor.BOTTOM_RIGHT, restoredModule.anchor());
        assertEquals(32, restoredModule.x());
        assertEquals(48, restoredModule.y());
        assertEquals(1.5f, restoredModule.scale());
    }

    @Test
    void supportsProfileImportRenameAndDeletionWithoutRemovingBuiltIns() throws IOException {
        ModuleManager manager = new ModuleManager();
        manager.register(new TestHudModule("fps"));
        HudProfileStore store = HudProfileStore.load(
                temporaryDirectory.resolve("hud-profiles.json"),
                manager,
                LoggerFactory.getLogger("hud-profile-test")
        );

        String importedName = store.importProfile(store.exportProfile("Default"));
        assertEquals("Default Imported", importedName);
        store.rename(importedName, "Arena");
        assertTrue(store.profileNames().contains("Arena"));
        store.delete("Arena");
        assertFalse(store.profileNames().contains("Arena"));
        assertThrows(IllegalArgumentException.class, () -> store.delete("Default"));
    }

    private static final class TestHudModule extends HudModule {
        private final BooleanSetting showAverage = addSetting(
                new BooleanSetting("show-average", "Show average", "", false)
        );

        private TestHudModule(String id) {
            super(id, id, "Test HUD module.", false);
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
