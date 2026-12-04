package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.waypoint.Waypoint;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Objects;

public final class WaypointRenameScreen extends MenuScaledScreen {
    private final Screen parent;
    private final WaypointStore store;
    private final Waypoint waypoint;
    private final Runnable save;
    private EditBox nameBox;
    private String errorMessage = "";

    public WaypointRenameScreen(Screen parent, WaypointStore store, Waypoint waypoint, Runnable save) {
        super(Component.literal("Rename waypoint"));
        this.parent = parent;
        this.store = Objects.requireNonNull(store, "store");
        this.waypoint = Objects.requireNonNull(waypoint, "waypoint");
        this.save = Objects.requireNonNull(save, "save");
    }

    @Override
    protected void initMenu() {
        int left = this.width / 2 - 150;
        int top = this.height / 2 - 45;
        nameBox = new EditBox(this.font, left, top + 26, 300, 20, Component.literal("Waypoint name"));
        nameBox.setMaxLength(48);
        nameBox.setValue(waypoint.name());
        addRenderableWidget(nameBox);
        addRenderableWidget(Button.builder(Component.literal("Save"), button -> {
                    try {
                        store.update(waypoint.withName(nameBox.getValue()));
                        save.run();
                        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
                    } catch (IllegalArgumentException error) {
                        errorMessage = error.getMessage();
                    }
                })
                .bounds(left + 86, top + 58, 64, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                .bounds(left + 156, top + 58, 64, 20)
                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        prepareMenuBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "WAYPOINT", "RENAME LOCATION");
        int left = this.width / 2 - 160;
        int top = this.height / 2 - 55;
        graphics.fill(left, top, left + 320, top + 102, UiTheme.PANEL);
        graphics.fill(left, top, left + 320, top + 2, UiTheme.ACCENT);
        graphics.text(this.font, "Rename waypoint", left + 12, top + 10, UiTheme.TEXT);
        if (!errorMessage.isBlank()) {
            graphics.text(this.font, errorMessage, left + 12, top + 84, UiTheme.DANGER);
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }
}
