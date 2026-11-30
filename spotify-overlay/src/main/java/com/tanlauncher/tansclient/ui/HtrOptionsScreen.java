package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ClientPreferences;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class HtrOptionsScreen extends Screen {
    private final Screen parent;

    public HtrOptionsScreen(Screen parent) {
        super(Component.literal("HTR settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Minecraft client = Minecraft.getInstance();
        int panelWidth = Math.min(700, this.width - 32);
        int panelLeft = (this.width - panelWidth) / 2;
        HtrScreenChrome.Panel panel = HtrScreenChrome.layout(
                this.width, this.height, 700, Math.min(460, this.height - 24));
        int buttonWidth = (panelWidth - 64) / 3;
        int gap = 8;
        int top = panel.top() + 88;
        List<Button> categories = new ArrayList<>();

        categories.add(category("Video", () -> new VideoSettingsScreen(this, client, client.options)));
        categories.add(category("Audio", () -> new SoundOptionsScreen(this, client.options)));
        categories.add(category("Controls", () -> new ControlsScreen(this, client.options)));
        categories.add(category("Language", () -> new LanguageSelectScreen(
                this, client.options, client.getLanguageManager())));
        categories.add(category("Chat", () -> new ChatOptionsScreen(this, client.options)));
        categories.add(category("Accessibility", () -> new AccessibilityOptionsScreen(this, client.options)));
        categories.add(category("Skin customization", () -> new SkinCustomizationScreen(this, client.options)));
        categories.add(category("Online safety", () -> new OnlineOptionsScreen(this, client.options)));
        categories.add(Button.builder(Component.literal("Resource packs"), button ->
                        client.setScreen(new PackSelectionScreen(
                                client.getResourcePackRepository(),
                                repository -> {
                                    client.reloadResourcePacks();
                                    client.setScreen(this);
                                },
                                client.getResourcePackDirectory(),
                                Component.literal("Resource packs"))))
                .build());

        for (int index = 0; index < categories.size(); index++) {
            int column = index % 3;
            int row = index / 3;
            Button category = categories.get(index);
            category.setWidth(buttonWidth);
            category.setHeight(28);
            category.setPosition(panelLeft + 24 + column * (buttonWidth + gap), top + row * 38);
            addRenderableWidget(category);
        }

        Button gameUi = Button.builder(Component.literal("HTR game UI settings"), button ->
                        client.setScreen(new UiPreferencesScreen(this)))
                .bounds(panelLeft + 24, top + 3 * 38, panelWidth - 48, 28)
                .build();
        addRenderableWidget(gameUi);
        addRenderableWidget(Button.builder(Component.literal("HTR Client"), button ->
                        client.setScreen(new ModuleMenuScreen(
                                this, TansClient.modules(), TansClient::saveModuleConfig)))
                .bounds(panelLeft + 24, top + 4 * 38, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Edit theme"), button ->
                        client.setScreen(new ThemeEditorScreen(this)))
                .bounds(panelLeft + 24 + buttonWidth + gap, top + 4 * 38, buttonWidth, 28)
                .build());
        ClientPreferences preferences = TansClient.preferences();
        addRenderableWidget(Button.builder(Component.literal(optionsLayoutLabel()), button -> {
                    boolean useVanilla = !preferences.vanillaOptionsLayout().value();
                    preferences.vanillaOptionsLayout().setValue(useVanilla);
                    TansClient.saveModuleConfig();
                    button.setMessage(Component.literal(optionsLayoutLabel()));
                    if (useVanilla) {
                        client.setScreen(new OptionsScreen(this, client.options));
                    }
                })
                .bounds(panelLeft + 24 + (buttonWidth + gap) * 2, top + 4 * 38, buttonWidth, 28)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(panelLeft + panelWidth - 108, panel.top() + panel.height() - 38, 84, 24)
                .build());
    }

    private Button category(String label, java.util.function.Supplier<Screen> screen) {
        return Button.builder(Component.literal(label), button ->
                        Minecraft.getInstance().setScreen(screen.get()))
                .build();
    }

    private static String optionsLayoutLabel() {
        return "Vanilla Options: " + (TansClient.preferences().vanillaOptionsLayout().value() ? "On" : "Off");
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                700, Math.min(460, this.height - 24), "SETTINGS", "MINECRAFT OPTIONS");
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().options.save();
        Minecraft.getInstance().setScreen(parent);
    }
}
