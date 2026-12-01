package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiText;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class HudEditorScreen extends Screen {
    private static final int SNAP_DISTANCE = 6;
    private static final int GRID_SIZE = 8;
    private static final int HANDLE_SIZE = 8;

    private final Screen parent;
    private final ClientPreferences preferences;
    private final Runnable save;
    private final HudProfileStore profiles;
    private final List<HudModule> hudModules;
    private final List<AbstractWidget> toolbarWidgets = new ArrayList<>();
    private final List<AbstractWidget> toolbarActionWidgets = new ArrayList<>();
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
    private int toolbarTop;
    private int profileButtonWidth;
    private int toolbarDividerX = -1;
    private double dragOffsetX;
    private double dragOffsetY;
    private double resizeStartX;
    private double resizeStartY;
    private float resizeStartScale;
    private int resizeStartWidth;
    private int resizeStartHeight;
    private boolean gridSnap = true;
    private boolean profileDropdownOpen;
    private boolean toolbarHidden;
    private boolean toolbarDockAvailable;
    private boolean forceToolbarVisible;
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
        toolbarWidgets.clear();
        toolbarActionWidgets.clear();
        toolbarDividerX = -1;
        panelWidth = Math.max(1, Math.min(this.width - 16, 720));
        panelLeft = Math.max(12, (this.width - panelWidth) / 2);
        boolean compact = panelWidth < 700;
        panelHeight = compact ? 106 : 82;
        toolbarTop = findToolbarTop();

        int rowOneY = toolbarTop + UiTheme.SPACE_5;
        profileButtonWidth = Math.min(160, Math.max(96, panelWidth / 3));
        profileButton = Button.builder(profileLabel(), button -> {
                    profileDropdownOpen = !profileDropdownOpen;
                    updateToolbarWidgetVisibility();
                })
                .bounds(panelLeft + UiTheme.SPACE_2, rowOneY, profileButtonWidth, UiTheme.SMALL_CONTROL_HEIGHT)
                .build();
        profileButton.active = true;
        addToolbarWidget(profileButton);

        int nameLeft = panelLeft + UiTheme.SPACE_2 * 2 + profileButtonWidth;
        int nameWidth = Math.max(1, panelLeft + panelWidth - UiTheme.SPACE_2 - nameLeft);
        profileName = new EditBox(this.font, nameLeft, rowOneY, nameWidth, UiTheme.SMALL_CONTROL_HEIGHT,
                Component.literal("Profile name"));
        profileName.setMaxLength(32);
        profileName.setValue(profiles.activeProfile());
        profileName.setHint(Component.literal("Profile name"));
        addToolbarWidget(profileName);
        int actionStartX = panelLeft + UiTheme.SPACE_2;
        int actionWidth = panelWidth - UiTheme.SPACE_2 * 2;
        String[] profileActions = {"New", "Duplicate", "Rename", "Delete"};
        String[] otherActions = {"Import", "Export", gridLabel(), "Reset", "Done"};
        int firstActionY = toolbarTop + UiTheme.SPACE_6;
        if (compact) {
            addActionGroup(profileActions, actionStartX, firstActionY, actionWidth);
            addActionGroup(otherActions, actionStartX, firstActionY + UiTheme.SPACE_6, actionWidth);
        } else {
            String[] actions = {
                    "New", "Duplicate", "Rename", "Delete",
                    "Import", "Export", gridLabel(), "Reset", "Done"
            };
            addActionGroup(actions, actionStartX, firstActionY, actionWidth);
        }
        updateProfileActions();
        updateToolbarWidgetVisibility();
    }

    private void addActionGroup(String[] actions, int left, int top, int availableWidth) {
        boolean divided = actions.length == 9;
        int[] widths = equalWidths(availableWidth - (divided ? UiTheme.SPACE_2 : 0), actions.length);
        int x = left;
        for (int index = 0; index < actions.length; index++) {
            if (divided && index == 4) {
                toolbarDividerX = x + UiTheme.SPACE_2 / 2;
                x += UiTheme.SPACE_2;
            }
            String action = actions[index];
            int width = widths[index];
            if (action.equals("New") || action.equals("Duplicate")
                    || action.equals("Rename") || action.equals("Delete")) {
                addProfileAction(action, x, top, width);
            } else {
                addToolbarAction(action, x, top, width);
            }
            x += width + UiTheme.SPACE_1;
        }
    }

    private void addToolbarWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
        toolbarWidgets.add(widget);
    }

    private void addProfileAction(String action, int x, int y, int width) {
        Button button = Button.builder(Component.literal(UiText.clamp(this.font, action, Math.max(1, width - UiTheme.SPACE_2))), clicked -> {
                    switch (action) {
                        case "New" -> createProfile();
                        case "Duplicate" -> duplicateProfile();
                        case "Rename" -> renameProfile();
                        case "Delete" -> deleteProfile();
                        default -> throw new IllegalStateException("Unknown HUD profile action: " + action);
                    }
                })
                .bounds(x, y, width, UiTheme.SMALL_CONTROL_HEIGHT)
                .build();
        if (action.equals("Rename")) {
            renameProfileButton = button;
        } else if (action.equals("Delete")) {
            deleteProfileButton = button;
        }
        addToolbarWidget(button);
        toolbarActionWidgets.add(button);
    }

    private void addToolbarAction(String action, int x, int y, int width) {
        Button button = Button.builder(Component.literal(UiText.clamp(this.font, action, Math.max(1, width - UiTheme.SPACE_2))), clicked -> {
                    switch (action) {
                        case "Import" -> importProfile();
                        case "Export" -> exportProfile();
                        case "Grid: On", "Grid: Off" -> {
                            gridSnap = !gridSnap;
                            clicked.setMessage(Component.literal(gridLabel()));
                        }
                        case "Reset" -> resetLayout();
                        case "Done" -> onClose();
                        default -> throw new IllegalStateException("Unknown HUD editor action: " + action);
                    }
                })
                .bounds(x, y, width, UiTheme.SMALL_CONTROL_HEIGHT)
                .build();
        addToolbarWidget(button);
        toolbarActionWidgets.add(button);
    }

    private String gridLabel() {
        return "Grid: " + (gridSnap ? "On" : "Off");
    }

    private int findToolbarTop() {
        int top = UiTheme.SPACE_2;
        int bottom = Math.max(top, this.height - panelHeight - UiTheme.SPACE_2);
        boolean topAvailable = toolbarAreaIsClear(top);
        boolean bottomAvailable = bottom != top && toolbarAreaIsClear(bottom);
        toolbarDockAvailable = topAvailable || bottomAvailable;
        return topAvailable ? top : bottomAvailable ? bottom : top;
    }

    private boolean toolbarAreaIsClear(int top) {
        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        int right = panelLeft + panelWidth;
        int bottom = top + panelHeight;
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
            int moduleLeft = module.screenX(client, globalScale);
            int moduleTop = module.screenY(client, globalScale);
            int moduleRight = moduleLeft + module.renderedWidth(client, globalScale);
            int moduleBottom = moduleTop + module.renderedHeight(client, globalScale);
            if (panelLeft < moduleRight && right > moduleLeft && top < moduleBottom && bottom > moduleTop) {
                return false;
            }
        }
        return true;
    }

    private boolean toolbarVisible() {
        return dragging == null && resizing == null && !toolbarHidden
                && (toolbarDockAvailable || forceToolbarVisible);
    }

    private void updateToolbarWidgetVisibility() {
        boolean visible = toolbarVisible();
        for (AbstractWidget widget : toolbarWidgets) {
            widget.visible = visible;
        }
        if (profileDropdownOpen) {
            for (AbstractWidget widget : toolbarActionWidgets) {
                widget.visible = false;
            }
        }
    }

    private int profileDropdownTop(int rowCount) {
        int menuHeight = rowCount * UiTheme.CONTROL_HEIGHT;
        int below = profileButton.getY() + profileButton.getHeight() + UiTheme.SPACE_1;
        return below + menuHeight <= this.height - UiTheme.SPACE_2
                ? below
                : Math.max(UiTheme.SPACE_2, profileButton.getY() - menuHeight - UiTheme.SPACE_1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);

        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        clearDisabledSelection();
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
            module.render(client, graphics, delta, globalScale);
            if (module == selected) {
                int left = module.screenX(client, globalScale);
                int top = module.screenY(client, globalScale);
                int right = left + module.renderedWidth(client, globalScale);
                int bottom = top + module.renderedHeight(client, globalScale);
                int highlightAlpha = UiTheme.currentTheme().designTokens().glass().highlightOpacity() * 255 / 100;
                graphics.fill(left, top, right, bottom, UiTheme.withAlpha(UiTheme.ACCENT, highlightAlpha));
                graphics.fill(left, top, right, top + 1, UiTheme.ACCENT);
                graphics.fill(left, bottom - 1, right, bottom, UiTheme.ACCENT);
                graphics.fill(left, top, left + 1, bottom, UiTheme.ACCENT);
                graphics.fill(right - 1, top, right, bottom, UiTheme.ACCENT);
                graphics.fill(right - HANDLE_SIZE, bottom - HANDLE_SIZE, right, bottom, UiTheme.ACCENT);
            }
        }

        updateToolbarWidgetVisibility();
        if (toolbarVisible()) {
            UiShape.rounded(graphics, panelLeft, toolbarTop, panelLeft + panelWidth,
                    toolbarTop + panelHeight, UiTheme.BORDER, UiTheme.RADIUS_PANEL);
            UiShape.rounded(graphics, panelLeft + 1, toolbarTop + 1,
                    panelLeft + panelWidth - 1, toolbarTop + panelHeight - 1,
                    UiTheme.PANEL, Math.max(0, UiTheme.RADIUS_PANEL - 1));
            graphics.drawString(this.font, UiTheme.text("HUD EDITOR"),
                    panelLeft + UiTheme.SPACE_2, toolbarTop + UiTheme.SPACE_1, UiTheme.TEXT);
            graphics.drawString(this.font,
                    UiTheme.text(UiText.clamp(this.font,
                            "Drag / arrows nudge / Space hides / G grid / H toolbar",
                            Math.max(1, panelWidth - 102 - UiTheme.SPACE_2))),
                    panelLeft + 102, toolbarTop + UiTheme.SPACE_1, UiTheme.TEXT_SECONDARY);
            if (toolbarDividerX >= 0) {
                graphics.fill(toolbarDividerX, toolbarTop + UiTheme.SPACE_6,
                        toolbarDividerX + 1, toolbarTop + UiTheme.SPACE_6 + UiTheme.SMALL_CONTROL_HEIGHT,
                        UiTheme.BORDER);
            }
        }

        if (!statusMessage.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text(UiText.clamp(
                            this.font, statusMessage, Math.max(1, this.width - UiTheme.SPACE_4))),
                    this.width / 2, this.height - UiTheme.SPACE_5, UiTheme.TEXT_SECONDARY);
        }
        super.render(graphics, mouseX, mouseY, delta);
        if (profileDropdownOpen && toolbarVisible()) {
            renderProfileDropdown(graphics, mouseX, mouseY);
        }
    }

    private void renderProfileDropdown(GuiGraphics graphics, int mouseX, int mouseY) {
        List<String> names = profiles.profileNames();
        int rowHeight = UiTheme.CONTROL_HEIGHT;
        int visibleRows = Math.min(names.size(), Math.max(1, (this.height - 16) / rowHeight));
        int left = profileButton.getX();
        int top = profileDropdownTop(visibleRows);
        int width = profileButton.getWidth();
        UiShape.rounded(graphics, left, top, left + width, top + visibleRows * rowHeight,
                UiTheme.BORDER, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, left + 1, top + 1, left + width - 1,
                top + visibleRows * rowHeight - 1, UiTheme.PANEL, Math.max(0, UiTheme.RADIUS_SMALL - 1));
        for (int index = 0; index < visibleRows; index++) {
            String name = names.get(index);
            int rowTop = top + index * rowHeight;
            boolean active = name.equals(profiles.activeProfile());
            if (active || (mouseX >= left && mouseX < left + width
                    && mouseY >= rowTop && mouseY < rowTop + rowHeight)) {
                graphics.fill(left + 1, rowTop, left + width - 1, rowTop + rowHeight,
                        active ? UiTheme.CARD_HOVER : UiTheme.CARD);
            }
            String label = (active ? "> " : "  ") + UiText.clamp(this.font, name, width - 28);
            graphics.drawString(this.font, UiTheme.text(label),
                    left + UiTheme.SPACE_2, rowTop + UiTheme.SPACE_2, active ? UiTheme.ACCENT : UiTheme.TEXT);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (profileDropdownOpen && toolbarVisible()) {
            List<String> names = profiles.profileNames();
            int rowHeight = UiTheme.CONTROL_HEIGHT;
            int visibleRows = Math.min(names.size(), Math.max(1, (this.height - 16) / rowHeight));
            int left = profileButton.getX();
            int top = profileDropdownTop(visibleRows);
            int right = left + profileButton.getWidth();
            int bottom = top + visibleRows * rowHeight;
            if (event.button() == 0 && event.x() >= left && event.x() < right
                    && event.y() >= top && event.y() < bottom) {
                int index = (int) ((event.y() - top) / rowHeight);
                selectProfile(names.get(index));
                return true;
            }
            if (event.x() >= profileButton.getX() && event.x() < profileButton.getX() + profileButton.getWidth()
                    && event.y() >= profileButton.getY()
                    && event.y() < profileButton.getY() + profileButton.getHeight()) {
                return super.mouseClicked(event, doubleClick);
            }
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
        }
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
            if (!module.isEnabled()) {
                continue;
            }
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
        toolbarTop = findToolbarTop();
        updateToolbarWidgetVisibility();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (profileDropdownOpen && toolbarVisible()) {
            int rowHeight = UiTheme.CONTROL_HEIGHT;
            int visibleRows = Math.min(profiles.profileNames().size(), Math.max(1, (this.height - 16) / rowHeight));
            int left = profileButton.getX();
            int top = profileDropdownTop(visibleRows);
            int right = left + profileButton.getWidth();
            int bottom = top + visibleRows * rowHeight;
            if (mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom) {
                return true;
            }
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = preferences.globalHudScale().value().floatValue();
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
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
        if (profileDropdownOpen && event.key() == GLFW.GLFW_KEY_ESCAPE) {
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
            return true;
        }
        if (super.keyPressed(event)) {
            return true;
        }
        if (getFocused() instanceof EditBox) {
            return false;
        }
        clearDisabledSelection();
        if (event.key() == GLFW.GLFW_KEY_G) {
            gridSnap = !gridSnap;
            rebuildWidgets();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_H) {
            if (toolbarDockAvailable) {
                toolbarHidden = !toolbarHidden;
            } else {
                forceToolbarVisible = !forceToolbarVisible;
            }
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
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

    private void selectProfile(String name) {
        profiles.select(name);
        profileName.setValue(name);
        profileButton.setMessage(profileLabel());
        profileDropdownOpen = false;
        statusMessage = "Selected " + name;
        save.run();
        updateToolbarWidgetVisibility();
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
            if (!selected.isEnabled()) {
                clearDisabledSelection();
            }
            save.run();
        } catch (IllegalStateException error) {
            statusMessage = error.getMessage();
        }
    }

    private void clearDisabledSelection() {
        if (selected != null && !selected.isEnabled()) {
            selected = null;
            dragging = null;
            resizing = null;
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
        int labelWidth = Math.max(1, profileButtonWidth - this.font.width("Profile:  v"));
        return Component.literal("Profile: " + UiText.clamp(this.font, profiles.activeProfile(), labelWidth) + " v");
    }

    private static int[] equalWidths(int availableWidth, int count) {
        int baseWidth = Math.max(1, (availableWidth - (count - 1) * UiTheme.SPACE_1) / count);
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
            if (!other.isEnabled() || other == moving) {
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
