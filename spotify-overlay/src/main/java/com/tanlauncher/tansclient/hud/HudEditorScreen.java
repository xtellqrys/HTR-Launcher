package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.ui.UiShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Objects;

public final class HudEditorScreen extends Screen {
    private static final int PANEL = 0xE612151C;
    private static final int BORDER = 0xFF3B414D;
    private static final int ACCENT = 0xFFB8A7E8;
    private static final int SNAP_DISTANCE = 6;
    private static final int GRID_SIZE = 8;
    private static final int HANDLE_SIZE = 8;

    private final Screen parent;
    private final ClientPreferences preferences;
    private final Runnable save;
    private final HudProfileStore profiles;
    private final List<HudModule> hudModules;
    private HudModule selected;
    private HudModule dragging;
    private HudModule resizing;
    private EditBox profileName;
    private Button profileButton;
    private Button renameProfileButton;
    private Button deleteProfileButton;
    private int panelLeft;
    private int panelWidth;
    private int panelHeight;
    private double dragOffsetX;
    private double dragOffsetY;
    private double resizeStartX;
    private double resizeStartY;
    private float resizeStartScale;
    private int resizeStartWidth;
    private int resizeStartHeight;
    private boolean gridSnap = true;
    private boolean pendingLayoutChanges;
    private String statusMessage = "";

    public HudEditorScreen(
            Screen parent,
            ModuleManager modules,
            ClientPreferences preferences,
            Runnable save,
            HudProfileStore profiles
    ) {
        super(Component.literal("HTR HUD Editor"));
        this.parent = parent;
        Objects.requireNonNull(modules, "modules");
        this.preferences = Objects.requireNonNull(preferences, "preferences");
        this.save = Objects.requireNonNull(save, "save");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.preferences.hudEditMode().setValue(true);
        this.hudModules = modules.hudModules().stream()
                .filter(HudModule.class::isInstance)
                .map(HudModule.class::cast)
                .toList();
    }

    @Override
    protected void init() {
        panelWidth = Math.max(1, this.width - 24);
        panelLeft = Math.max(12, (this.width - panelWidth) / 2);
        panelHeight = panelWidth < 480 ? 116 : 108;

        int rowOneY = 30;
        int selectorWidth = Math.min(150, Math.max(80, (panelWidth - 34) / 2));
        profileButton = Button.builder(profileLabel(), button -> cycleProfile())
                .bounds(panelLeft + 10, rowOneY, selectorWidth, 20)
                .build();
        profileButton.active = profiles.profileNames().size() > 1;
        addRenderableWidget(profileButton);

        int nameLeft = panelLeft + 18 + selectorWidth;
        int nameWidth = Math.max(65, panelLeft + panelWidth - 10 - nameLeft);
        profileName = new EditBox(this.font, nameLeft, rowOneY, nameWidth, 20,
                Component.literal("Profile name"));
        profileName.setMaxLength(32);
        profileName.setValue(profiles.activeProfile());
        profileName.setHint(Component.literal("Profile name"));
        addRenderableWidget(profileName);

        int actionY = 56;
        String[] firstRow = {"New", "Duplicate", "Rename", "Delete"};
        int[] firstWidths = panelWidth < 480 ? equalWidths(panelWidth - 20, firstRow.length) : new int[]{64, 82, 70, 60};
        int x = panelLeft + 10;
        for (int index = 0; index < firstRow.length; index++) {
            addProfileAction(firstRow[index], x, actionY, firstWidths[index]);
            x += firstWidths[index] + 4;
        }

        int secondRowY = 82;
        String[] secondRow = {"Import", "Export", gridSnap ? "Grid: On" : "Grid: Off", "Reset", "Done"};
        int[] secondWidths = panelWidth < 480
                ? equalWidths(panelWidth - 20, secondRow.length)
                : new int[]{66, 66, 82, 70, 64};
        x = panelLeft + 10;
        for (int index = 0; index < secondRow.length; index++) {
            String action = secondRow[index];
            int width = secondWidths[index];
            Button button = Button.builder(Component.literal(action), clicked -> {
                        switch (action) {
                            case "Import" -> importProfile();
                            case "Export" -> exportProfile();
                            case "Grid: On", "Grid: Off" -> {
                                gridSnap = !gridSnap;
                                clicked.setMessage(Component.literal(gridSnap ? "Grid: On" : "Grid: Off"));
                            }
                            case "Reset" -> resetLayout();
                            case "Done" -> onClose();
                            default -> throw new IllegalStateException("Unknown HUD editor action: " + action);
                        }
                    })
                    .bounds(x, secondRowY, width, 20)
                    .build();
            addRenderableWidget(button);
            x += width + 4;
        }
        updateProfileActions();
    }

    private void addProfileAction(String action, int x, int y, int width) {
        Button button = Button.builder(Component.literal(action), clicked -> {
                    switch (action) {
                        case "New" -> createProfile();
                        case "Duplicate" -> duplicateProfile();
                        case "Rename" -> renameProfile();
                        case "Delete" -> deleteProfile();
                        default -> throw new IllegalStateException("Unknown HUD profile action: " + action);
                    }
                })
                .bounds(x, y, width, 20)
                .build();
        if (action.equals("Rename")) {
            renameProfileButton = button;
        } else if (action.equals("Delete")) {
            deleteProfileButton = button;
        }
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0xB80B0D12);
        UiShape.rounded(graphics, panelLeft, 8, panelLeft + panelWidth, panelHeight, PANEL, 10);
        graphics.fill(panelLeft + 10, 8, panelLeft + panelWidth - 10, 9, ACCENT);
        graphics.drawString(this.font, "HUD EDITOR", panelLeft + 12, 14, 0xFFF2F3F6);
        String help = "Drag to move; resize from the corner; arrows nudge; Space toggles; G toggles grid.";
        graphics.drawString(this.font, help, panelLeft + 102, 14, 0xFFB2B7C2);

        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        for (HudModule module : hudModules) {
            module.render(client, graphics, delta, globalScale);
            int left = module.screenX(client, globalScale);
            int top = module.screenY(client, globalScale);
            int right = left + module.renderedWidth(client, globalScale);
            int bottom = top + module.renderedHeight(client, globalScale);
            int outline = module == selected ? ACCENT : module.isEnabled() ? 0xFF808994 : 0xFF555C67;
            graphics.fill(left, top, right, top + 1, outline);
            graphics.fill(left, bottom - 1, right, bottom, outline);
            graphics.fill(left, top, left + 1, bottom, outline);
            graphics.fill(right - 1, top, right, bottom, outline);
            graphics.fill(right - HANDLE_SIZE, bottom - HANDLE_SIZE, right, bottom, outline);
            graphics.drawString(
                    this.font,
                    module.name() + (module.isEnabled() ? " [ON]" : " [OFF]"),
                    left + 2,
                    Math.max(panelHeight + 4, top - 10),
                    outline
            );
            if (module == selected) {
                graphics.fill(left, top, right, bottom, 0x182D2850);
            }
        }

        if (!statusMessage.isEmpty()) {
            graphics.drawCenteredString(this.font, statusMessage, this.width / 2, this.height - 44, 0xFFFFCF78);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        for (int index = hudModules.size() - 1; index >= 0; index--) {
            HudModule module = hudModules.get(index);
            int left = module.screenX(client, globalScale);
            int top = module.screenY(client, globalScale);
            int right = left + module.renderedWidth(client, globalScale);
            int bottom = top + module.renderedHeight(client, globalScale);
            if (event.x() >= right - HANDLE_SIZE && event.x() <= right + 2
                    && event.y() >= bottom - HANDLE_SIZE && event.y() <= bottom + 2) {
                selected = module;
                resizing = module;
                resizeStartX = event.x();
                resizeStartY = event.y();
                resizeStartScale = module.scale();
                resizeStartWidth = Math.max(1, right - left);
                resizeStartHeight = Math.max(1, bottom - top);
                return true;
            }
            if (module.contains(client, event.x(), event.y(), globalScale)) {
                selected = module;
                dragging = module;
                dragOffsetX = event.x() - left;
                dragOffsetY = event.y() - top;
                return true;
            }
        }
        selected = null;
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() != 0 || (dragging == null && resizing == null)) {
            return super.mouseDragged(event, deltaX, deltaY);
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        if (resizing != null) {
            double change = (event.x() - resizeStartX + event.y() - resizeStartY)
                    / (resizeStartWidth + (double) resizeStartHeight);
            resizing.setScale(Math.clamp(resizeStartScale * (1.0f + (float) change), 0.5f, 2.0f));
            pendingLayoutChanges = true;
            return true;
        }

        int elementWidth = dragging.renderedWidth(client, globalScale);
        int elementHeight = dragging.renderedHeight(client, globalScale);
        int maxX = Math.max(0, this.width - elementWidth);
        int maxY = Math.max(0, this.height - elementHeight);
        int nextX = (int) Math.round(event.x() - dragOffsetX);
        int nextY = (int) Math.round(event.y() - dragOffsetY);
        if (gridSnap) {
            nextX = Math.round(nextX / (float) GRID_SIZE) * GRID_SIZE;
            nextY = Math.round(nextY / (float) GRID_SIZE) * GRID_SIZE;
        }
        nextX = snap(nextX, elementWidth, maxX, true, dragging, client, globalScale);
        nextY = snap(nextY, elementHeight, maxY, false, dragging, client, globalScale);
        dragging.moveToScreen(nextX, nextY, client, globalScale);
        pendingLayoutChanges = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pendingLayoutChanges) {
            save.run();
            pendingLayoutChanges = false;
        }
        dragging = null;
        resizing = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        for (HudModule module : hudModules) {
            if (module.contains(client, mouseX, mouseY, globalScale)) {
                selected = module;
                float nextScale = module.scale() + (verticalAmount > 0 ? 0.1f : -0.1f);
                module.setScale(Math.clamp(nextScale, 0.5f, 2.0f));
                save.run();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event)) {
            return true;
        }
        if (getFocused() instanceof EditBox) {
            return false;
        }
        if (event.key() == GLFW.GLFW_KEY_G) {
            gridSnap = !gridSnap;
            rebuildWidgets();
            return true;
        }
        if (selected == null) {
            return false;
        }
        if (event.key() == GLFW.GLFW_KEY_SPACE) {
            toggleSelected();
            return true;
        }
        int nudge = 1;
        int deltaX = event.key() == GLFW.GLFW_KEY_LEFT ? -nudge
                : event.key() == GLFW.GLFW_KEY_RIGHT ? nudge : 0;
        int deltaY = event.key() == GLFW.GLFW_KEY_UP ? -nudge
                : event.key() == GLFW.GLFW_KEY_DOWN ? nudge : 0;
        if (deltaX != 0 || deltaY != 0) {
            Minecraft client = Minecraft.getInstance();
            float globalScale = preferences.globalHudScale().value().floatValue();
            selected.moveToScreen(
                    selected.screenX(client, globalScale) + deltaX,
                    selected.screenY(client, globalScale) + deltaY,
                    client,
                    globalScale
            );
            save.run();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        preferences.hudEditMode().setValue(false);
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    private void cycleProfile() {
        List<String> names = profiles.profileNames();
        int next = (names.indexOf(profiles.activeProfile()) + 1) % names.size();
        selectProfile(names.get(next));
    }

    private void selectProfile(String name) {
        profiles.select(name);
        profileName.setValue(name);
        profileButton.setMessage(profileLabel());
        statusMessage = "Selected " + name;
        save.run();
    }

    private void createProfile() {
        runProfileAction(() -> profiles.create(profileName.getValue()));
    }

    private void duplicateProfile() {
        runProfileAction(() -> profiles.duplicate(profiles.activeProfile(), profileName.getValue()));
    }

    private void renameProfile() {
        runProfileAction(() -> profiles.rename(profiles.activeProfile(), profileName.getValue()));
    }

    private void deleteProfile() {
        runProfileAction(() -> profiles.delete(profiles.activeProfile()));
    }

    private void runProfileAction(Runnable action) {
        try {
            action.run();
            profileName.setValue(profiles.activeProfile());
            profileButton.setMessage(profileLabel());
            statusMessage = "Active profile: " + profiles.activeProfile();
            save.run();
            updateProfileActions();
        } catch (IllegalArgumentException error) {
            statusMessage = error.getMessage();
        }
    }

    private void importProfile() {
        try {
            String imported = profiles.importProfile(Minecraft.getInstance().keyboardHandler.getClipboard());
            profileName.setValue(imported);
            profileButton.setMessage(profileLabel());
            statusMessage = "Imported " + imported;
            save.run();
            updateProfileActions();
        } catch (IllegalArgumentException error) {
            statusMessage = error.getMessage();
        }
    }

    private void exportProfile() {
        Minecraft.getInstance().keyboardHandler.setClipboard(profiles.exportProfile(profiles.activeProfile()));
        statusMessage = "Copied profile JSON to clipboard.";
    }

    private void resetLayout() {
        for (HudModule module : hudModules) {
            module.setAnchor(HudModule.Anchor.TOP_LEFT);
            module.setLayout(8, 8, 1.0f);
        }
        statusMessage = "HUD positions, anchors, and scales reset.";
        save.run();
    }

    private void toggleSelected() {
        if (selected == null) {
            return;
        }
        try {
            selected.setEnabled(!selected.isEnabled());
            statusMessage = selected.name() + (selected.isEnabled() ? " shown." : " hidden.");
            save.run();
        } catch (IllegalStateException error) {
            statusMessage = error.getMessage();
        }
    }

    private void updateProfileActions() {
        boolean builtIn = List.of("Default", "PvP", "Minimal").stream()
                .anyMatch(name -> name.equalsIgnoreCase(profiles.activeProfile()));
        if (renameProfileButton != null) {
            renameProfileButton.active = !builtIn;
        }
        if (deleteProfileButton != null) {
            deleteProfileButton.active = !builtIn;
        }
    }

    private Component profileLabel() {
        return Component.literal("Profile: " + profiles.activeProfile());
    }

    private static int[] equalWidths(int availableWidth, int count) {
        int baseWidth = Math.max(1, (availableWidth - (count - 1) * 4) / count);
        int[] widths = new int[count];
        java.util.Arrays.fill(widths, baseWidth);
        return widths;
    }

    private int snap(
            int position,
            int elementSize,
            int maxPosition,
            boolean horizontal,
            HudModule moving,
            Minecraft client,
            float globalScale
    ) {
        int best = Math.clamp(position, 0, maxPosition);
        int bestDistance = SNAP_DISTANCE + 1;
        int[] edgeCandidates = {0, maxPosition};
        for (int candidate : edgeCandidates) {
            int distance = Math.abs(position - candidate);
            if (distance <= SNAP_DISTANCE && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        for (HudModule other : hudModules) {
            if (other == moving) {
                continue;
            }
            int otherPosition = horizontal ? other.screenX(client, globalScale) : other.screenY(client, globalScale);
            int otherSize = horizontal
                    ? other.renderedWidth(client, globalScale)
                    : other.renderedHeight(client, globalScale);
            int[] candidates = {
                    otherPosition,
                    otherPosition + otherSize - elementSize,
                    otherPosition + otherSize,
                    otherPosition - elementSize,
                    otherPosition + (otherSize - elementSize) / 2
            };
            for (int candidate : candidates) {
                int bounded = Math.clamp(candidate, 0, maxPosition);
                int distance = Math.abs(position - bounded);
                if (distance <= SNAP_DISTANCE && distance < bestDistance) {
                    best = bounded;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }
}
