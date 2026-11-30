package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.modules.visual.FullbrightModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.waypoint.Waypoint;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.Set;

public final class ModuleMenuScreen extends Screen {
    private static final int CARD_HEIGHT = 178;
    private static final int CARD_GAP = 12;
    private static final int CONTENT_TOP = 118;
    private static final int CONTENT_BOTTOM = 18;
    private static final Set<String> COMBAT_FILTER_IDS =
            Set.of("reach-display", "cooldowns", "attack-indicator");

    private final Screen parent;
    private final ModuleManager modules;
    private final Runnable save;
    private final Map<Module, CardWidgets> cardWidgets = new LinkedHashMap<>();
    private final Map<Module, String> moduleTitles = new LinkedHashMap<>();
    private final Map<Module, List<String>> moduleDescriptions = new LinkedHashMap<>();
    private final Map<String, WaypointWidgets> waypointWidgets = new LinkedHashMap<>();
    private final List<Module> filteredModules = new ArrayList<>();
    private int sidebarWidth = 230;
    private int contentLeft = 250;
    private Tab selectedTab;
    private String selectedFilter = "ALL";
    private String searchText = "";
    private int scrollRow;
    private boolean sortByCategory;
    private EditBox searchBox;
    private Button serverCompatibleModeButton;
    private Button sidebarEditHud;
    private Button sidebarExport;
    private Button sidebarImport;
    private boolean draggingScrollbar;
    private String statusMessage = "";

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save) {
        this(parent, modules, save, Tab.MODS);
    }

    private void renderProfiles(GuiGraphics graphics) {
        graphics.drawString(this.font, "HUD profiles", contentLeft, 74, UiTheme.TEXT);
        graphics.drawString(this.font, "Profile positions, visibility, scale, and module settings are stored independently.",
                contentLeft, 96, UiTheme.TEXT_SECONDARY);
        List<String> names = TansClient.hudProfiles().profileNames();
        int y = 132;
        for (String name : names) {
            UiShape.rounded(graphics, contentLeft, y, this.width - 20, y + 30,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.CARD_HOVER : UiTheme.CARD, 4);
            graphics.drawString(this.font, name, contentLeft + 10, y + 10,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.TEXT : UiTheme.TEXT_SECONDARY);
            if (name.equals(TansClient.hudProfiles().activeProfile())) {
                graphics.drawString(this.font, "ACTIVE", this.width - 74, y + 10, UiTheme.ACCENT);
            }
            y += 38;
        }
    }

    private void renderTheme(GuiGraphics graphics) {
        graphics.drawString(this.font, "HTR theme", contentLeft, 74, UiTheme.TEXT);
        graphics.drawString(this.font, "Colors, gradients, font, corner radius, and blur availability sync from the launcher.",
                contentLeft, 96, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, "The in-game editor saves a local override; reset it to follow launcher changes.",
                contentLeft, 114, UiTheme.TEXT_SECONDARY);
    }

    private ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save, Tab selectedTab) {
        super(Component.literal("HTR Client"));
        this.parent = parent;
        this.modules = Objects.requireNonNull(modules, "modules");
        this.save = Objects.requireNonNull(save, "save");
        this.selectedTab = selectedTab;
        this.sortByCategory = TansClient.preferences().moduleSortByCategory().value();
    }

    @Override
    protected void init() {
        sidebarWidth = Math.max(200, (int) Math.round(this.width * 0.20));
        contentLeft = sidebarWidth + 20;
        int tabWidth = 92;
        int tabGap = 4;
        int tabStripWidth = tabWidth * 5 + tabGap * 4;
        int tabsLeft = Math.max(12, Math.min(
                this.width - 96 - tabStripWidth - 8,
                (this.width - tabStripWidth) / 2
        ));
        for (int index = 0; index < Tab.values().length; index++) {
            Tab tab = Tab.values()[index];
            addRenderableWidget(Button.builder(Component.literal(tab.title), button -> selectTab(tab))
                    .bounds(tabsLeft + index * (tabWidth + tabGap), 18, tabWidth, UiTheme.CONTROL_HEIGHT)
                    .build());
        }
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(this.width - 96, 18, 76, UiTheme.CONTROL_HEIGHT)
                .build());

        if (selectedTab == Tab.MODS) {
            initModuleControls();
        } else if (selectedTab == Tab.SETTINGS) {
            initSettingsControls();
        } else if (selectedTab == Tab.WAYPOINTS) {
            initWaypointControls();
        } else if (selectedTab == Tab.PROFILES) {
            initProfileControls();
        } else {
            initThemeControls();
        }
    }

    private void initModuleControls() {
        sidebarEditHud = Button.builder(Component.literal("Edit HUD layout"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(12, this.height - 48, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        sidebarExport = Button.builder(Component.literal("Export config"), button -> {
                    try {
                        statusMessage = "Exported to " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not export config: " + error.getMessage();
                    }
                })
                .bounds(12, this.height - 104, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        sidebarImport = Button.builder(Component.literal("Import config"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        statusMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not import config: " + error.getMessage();
                    }
                })
                .bounds(12, this.height - 76, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        addRenderableWidget(sidebarEditHud);
        addRenderableWidget(sidebarExport);
        addRenderableWidget(sidebarImport);

        int contentWidth = Math.max(140, this.width - contentLeft - 20);
        int searchWidth = Math.max(140, Math.min(260, contentWidth / 3));
        searchBox = new EditBox(this.font, this.width - 20 - 118 - 8 - searchWidth, 90,
                searchWidth, UiTheme.SMALL_CONTROL_HEIGHT, Component.literal("Search modules"));
        searchBox.setHint(Component.literal("Search by name or description"));
        searchBox.setValue(searchText);
        searchBox.setResponder(value -> {
            searchText = value;
            refreshCards();
        });
        addRenderableWidget(searchBox);

        int filterX = contentLeft;
        String[] filters = {"ALL", "HUD", "PVP", "UTILITY", "VISUAL", "PERF", "FAV"};
        int[] widths = {36, 38, 40, 58, 50, 45, 38};
        for (int index = 0; index < filters.length; index++) {
            String filter = filters[index];
            addRenderableWidget(Button.builder(Component.literal(filter), button -> {
                        selectedFilter = filter;
                        scrollRow = 0;
                        refreshCards();
                    })
                    .bounds(filterX, 66, widths[index], 20)
                    .build());
            filterX += widths[index] + 3;
        }
        addRenderableWidget(Button.builder(
                        Component.literal(sortByCategory ? "Sort: Category" : "Sort: A-Z"),
                        button -> {
                            sortByCategory = !sortByCategory;
                            TansClient.preferences().moduleSortByCategory().setValue(sortByCategory);
                            save.run();
                            button.setMessage(Component.literal(sortByCategory ? "Sort: Category" : "Sort: A-Z"));
                            refreshCards();
                        })
                .bounds(this.width - 138, 90, 118, UiTheme.SMALL_CONTROL_HEIGHT)
                .build());

        for (Module module : modules.all()) {
            CardWidgets widgets = createCardWidgets(module);
            cardWidgets.put(module, widgets);
            addRenderableWidget(widgets.status);
            addRenderableWidget(widgets.options);
            addRenderableWidget(widgets.gear);
            addRenderableWidget(widgets.favorite);
        }
        refreshCards();
    }

    private CardWidgets createCardWidgets(Module module) {
        int contentWidth = this.width - contentLeft - 20;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        moduleTitles.put(module, UiText.clamp(this.font, module.name(), cardWidth - 32));
        moduleDescriptions.put(module, UiText.wrap(this.font, module.description(), cardWidth - 28, 2));
        Button status = new ModuleStatusButton(module, button -> {
                    if (module.isLocked()) {
                        statusMessage = "This module is locked in this build.";
                        return;
                    }
                    try {
                        module.setEnabled(!module.isEnabled());
                        statusMessage = "";
                        save.run();
                    } catch (IllegalStateException error) {
                        statusMessage = error.getMessage();
                    }
                    refreshCards();
                });
        Button options = Button.builder(Component.literal("OPTIONS"), button ->
                        Minecraft.getInstance().setScreen(new ModuleOptionsScreen(this, module, save)))
                .tooltip(Tooltip.create(Component.literal(module.description())))
                .bounds(0, 0, 100, 18)
                .build();
        options.active = !module.isLocked();
        Button gear = new ModuleIconButton(module, false, button ->
                Minecraft.getInstance().setScreen(new ModuleOptionsScreen(this, module, save)));
        gear.active = !module.isLocked();
        Button favorite = new ModuleIconButton(module, true, button -> {
                    module.setFavorite(!module.isFavorite());
                    save.run();
                    refreshCards();
                });
        return new CardWidgets(module, status, options, gear, favorite);
    }

    private void initSettingsControls() {
        int left = contentLeft;
        int y = 72;
        addRenderableWidget(Button.builder(Component.literal("Manage HTR keybinds"), button ->
                        Minecraft.getInstance().setScreen(new KeybindManagerScreen(this)))
                .bounds(left, y + 34, 230, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Edit HUD layout"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(left, y + 68, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(hudEditModeLabel()), button -> {
                    var setting = TansClient.preferences().hudEditMode();
                    setting.setValue(!setting.value());
                    button.setMessage(Component.literal(hudEditModeLabel()));
                    save.run();
                })
                .bounds(left + 158, y + 68, 210, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Global HUD scale -"), button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.max(setting.minimum(), setting.value() - setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left, y + 102, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Global HUD scale +"), button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.min(setting.maximum(), setting.value() + setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left + 158, y + 102, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(menuScaleText("-")), button ->
                        adjustMenuSetting(TansClient.preferences().menuScale(), -1))
                .bounds(left, y + 136, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(menuScaleText("+")), button ->
                        adjustMenuSetting(TansClient.preferences().menuScale(), 1))
                .bounds(left + 158, y + 136, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(menuOpacityText("-")), button ->
                        adjustMenuSetting(TansClient.preferences().menuOpacity(), -1))
                .bounds(left, y + 170, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(menuOpacityText("+")), button ->
                        adjustMenuSetting(TansClient.preferences().menuOpacity(), 1))
                .bounds(left + 158, y + 170, 150, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(themeColorText()), button -> {
                    cycleThemeColor();
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left, y + 204, 220, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Customize game UI"), button ->
                        Minecraft.getInstance().setScreen(new UiPreferencesScreen(this)))
                .bounds(left, y + 272, 230, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Edit in-game theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(left, y + 238, 178, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reset all modules"), button -> {
                    for (Module module : modules.all()) {
                        module.resetSettings();
                        if (!module.isLocked() && module.isEnabled()) {
                            module.setEnabled(false);
                        }
                        module.setFavorite(false);
                    }
                    TansClient.preferences().reset();
                    save.run();
                    statusMessage = "Modules restored to defaults.";
                })
                .bounds(left, y + 306, 178, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Export config"), button -> {
                    try {
                        statusMessage = "Exported to " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left, y + 340, 128, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Import exported config"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        statusMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left + 136, y + 340, 170, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("FPS benchmark"), button ->
                        Minecraft.getInstance().setScreen(new PerformanceBenchmarkScreen(this)))
                .bounds(left, y + 374, 178, 22)
                .build());
        serverCompatibleModeButton = Button.builder(
                        Component.literal(serverCompatibleModeLabel()),
                        button -> {
                            var setting = TansClient.preferences().serverCompatibleMode();
                            setting.setValue(!setting.value());
                            if (setting.value()) {
                                FullbrightModule.enforceServerSafety();
                            }
                            button.setMessage(Component.literal(serverCompatibleModeLabel()));
                            save.run();
                        })
                .bounds(left, y + 408, 260, 22)
                .build();
        addRenderableWidget(serverCompatibleModeButton);
    }

    private void adjustMenuSetting(com.tanlauncher.tansclient.setting.NumberSetting setting, int direction) {
        setting.setValue(Math.max(
                setting.minimum(),
                Math.min(setting.maximum(), setting.value() + setting.step() * direction)
        ));
        save.run();
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
    }

    private void initWaypointControls() {
        WaypointStore store = TansClient.waypoints();
        Button addWaypoint = Button.builder(Component.literal("Add at current location"), button -> {
                    try {
                        Waypoint waypoint = store.addCurrent(Minecraft.getInstance(), "Waypoint " + (store.all().size() + 1));
                        TansClient.saveWaypoints();
                        statusMessage = "Added " + waypoint.name() + ".";
                        refreshWaypointScreen();
                    } catch (IllegalStateException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(contentLeft, 66, 190, 22)
                .build();
        addWaypoint.active = WaypointStore.currentContext(Minecraft.getInstance()).isPresent();
        addRenderableWidget(addWaypoint);

        for (Waypoint waypoint : store.all()) {
            Button rename = Button.builder(Component.literal("Rename"), button ->
                            Minecraft.getInstance().setScreen(new WaypointRenameScreen(
                                    this, store, waypoint, TansClient::saveWaypoints)))
                    .bounds(0, 0, 64, 20)
                    .build();
            Button color = Button.builder(Component.literal("Color"), button -> {
                        store.update(waypoint.withColor(nextWaypointColor(waypoint.color())));
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    })
                    .bounds(0, 0, 58, 20)
                    .build();
            Button icon = Button.builder(Component.literal("Icon"), button -> {
                        store.update(waypoint.withIcon(nextWaypointIcon(waypoint.icon())));
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    })
                    .bounds(0, 0, 62, 20)
                    .build();
            Button delete = Button.builder(Component.literal("Delete"), button -> {
                        store.remove(waypoint.id());
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    })
                    .bounds(0, 0, 58, 20)
                    .build();
            waypointWidgets.put(waypoint.id(), new WaypointWidgets(waypoint, rename, color, icon, delete));
            addRenderableWidget(rename);
            addRenderableWidget(color);
            addRenderableWidget(icon);
            addRenderableWidget(delete);
        }
        updateWaypointWidgets();
    }

    private void initProfileControls() {
        int y = 72;
        addRenderableWidget(Button.builder(
                        Component.literal("Active HUD profile: " + TansClient.hudProfiles().activeProfile()),
                        button -> {
                            List<String> names = TansClient.hudProfiles().profileNames();
                            int next = (names.indexOf(TansClient.hudProfiles().activeProfile()) + 1) % names.size();
                            TansClient.hudProfiles().select(names.get(next));
                            save.run();
                            Minecraft.getInstance().setScreen(
                                    new ModuleMenuScreen(parent, modules, save, Tab.PROFILES));
                        })
                .bounds(contentLeft, y, 250, 24)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Edit HUD layouts and profiles"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(contentLeft, y + 38, 250, 24)
                .build());
    }

    private void initThemeControls() {
        addRenderableWidget(Button.builder(Component.literal("Edit in-game theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(contentLeft, 72, 220, 24)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Use launcher theme"), button -> {
                    try {
                        TansClient.resetThemeOverride();
                        statusMessage = "Launcher theme restored.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not restore launcher theme: " + error.getMessage();
                    }
                })
                .bounds(contentLeft, 108, 220, 24)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        double opacity = TansClient.preferences().menuOpacity().value();
        int mappedMouseX = (int) Math.round(MenuScale.mapX(mouseX, this.width));
        int mappedMouseY = (int) Math.round(MenuScale.mapY(mouseY, this.height));
        graphics.fill(0, 0, this.width, this.height, 0x55070A10);
        MenuScale.push(graphics, this.width, this.height);
        UiShape.rounded(graphics, 0, 0, this.width, this.height, UiTheme.BORDER, 8);
        UiShape.rounded(graphics, 1, 1, this.width - 1, this.height - 1,
                MenuScale.withAlpha(UiTheme.PANEL, opacity), 7);
        UiShape.rounded(graphics, 1, 1, this.width - 1, 54,
                MenuScale.withAlpha(UiTheme.HEADER, opacity), 7);
        graphics.fill(1, 53, this.width - 1, 54, TansClient.preferences().themeColor().value());
        UiText.drawTracked(graphics, this.font, "HTR CLIENT", 20, 24, UiTheme.TEXT, 1);
        graphics.drawString(this.font, "MODULE LIBRARY", 20, 39, UiTheme.TEXT_MUTED, false);

        renderSidebar(graphics, opacity);
        if (selectedTab == Tab.MODS) {
            renderModuleCards(graphics, mappedMouseX, mappedMouseY);
        } else if (selectedTab == Tab.SETTINGS) {
            renderSettings(graphics);
        } else if (selectedTab == Tab.WAYPOINTS) {
            renderWaypoints(graphics);
        } else if (selectedTab == Tab.PROFILES) {
            renderProfiles(graphics);
        } else {
            renderTheme(graphics);
        }

        if (!statusMessage.isBlank()) {
            graphics.drawString(this.font, trim(statusMessage, 90), contentLeft, this.height - 18,
                    statusMessage.startsWith("Could not") ? 0xFFFF7777 : UiTheme.TEXT_SECONDARY, false);
        }
        super.render(
                graphics,
                mappedMouseX,
                mappedMouseY,
                delta
        );
        MenuScale.pop(graphics);
    }

    private void renderModuleCards(GuiGraphics graphics, int mouseX, int mouseY) {
        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int top = CONTENT_TOP;
        int maxRows = Math.max(1, (this.height - top - CONTENT_BOTTOM + CARD_GAP) / (CARD_HEIGHT + CARD_GAP));
        int end = Math.min(filteredModules.size(), (scrollRow + maxRows) * columns);
        int start = Math.min(filteredModules.size(), scrollRow * columns);

        for (int index = start; index < end; index++) {
            Module module = filteredModules.get(index);
            int visibleIndex = index - start;
            int column = visibleIndex % columns;
            int row = visibleIndex / columns;
            int left = contentLeft + column * (cardWidth + CARD_GAP);
            int cardTop = top + row * (CARD_HEIGHT + CARD_GAP);
            boolean hovered = mouseX >= left && mouseX < left + cardWidth
                    && mouseY >= cardTop && mouseY < cardTop + CARD_HEIGHT;
            UiShape.rounded(graphics, left, cardTop, left + cardWidth, cardTop + CARD_HEIGHT,
                    hovered ? UiTheme.CARD_HOVER : UiTheme.CARD, 5);
            graphics.fill(left, cardTop, left + cardWidth, cardTop + 1,
                    module.isEnabled() ? UiTheme.SUCCESS : UiTheme.BORDER);
            int iconSize = 34;
            IconTexture.drawModule(graphics, module.id(), left + cardWidth / 2, cardTop + 42, iconSize);
            graphics.drawCenteredString(this.font, moduleTitles.getOrDefault(module, module.name()),
                    left + cardWidth / 2, cardTop + 65, UiTheme.TEXT);
            if (module.isNew()) {
                graphics.fill(left + cardWidth - 44, cardTop + 8, left + cardWidth - 9, cardTop + 20,
                        0xFFB63C55);
                UiText.drawTrackedCentered(graphics, this.font, "NEW", left + cardWidth - 26,
                        cardTop + 10, UiTheme.TEXT, 0);
            }
            List<String> descriptionLines = moduleDescriptions.getOrDefault(module, List.of());
            for (int line = 0; line < descriptionLines.size(); line++) {
                graphics.drawCenteredString(this.font, descriptionLines.get(line), left + cardWidth / 2,
                        cardTop + 83 + line * 10, UiTheme.TEXT_SECONDARY);
            }
            UiText.drawTrackedCentered(graphics, this.font, moduleCategoryLabel(module),
                    left + cardWidth / 2, cardTop + 109, UiTheme.TEXT_MUTED, 1);
            CardWidgets widgets = cardWidgets.get(module);
            if (widgets != null) {
                int buttonY = cardTop + 128;
                widgets.options.setPosition(left + 10, buttonY);
                widgets.options.setHeight(22);
                widgets.options.setWidth(Math.max(60, cardWidth - 50));
                widgets.gear.setPosition(left + cardWidth - 34, buttonY);
                widgets.gear.setHeight(22);
                widgets.status.setPosition(left + 10, cardTop + 154);
                widgets.status.setHeight(18);
                widgets.status.setWidth(cardWidth - 20);
                widgets.favorite.setPosition(left + 8, cardTop + 7);
                widgets.favorite.setHeight(20);
            }
        }

        if (filteredModules.isEmpty()) {
            graphics.drawCenteredString(this.font, "No modules match this search.",
                    contentLeft + contentWidth / 2, this.height / 2, UiTheme.TEXT_SECONDARY);
        }
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        if (totalRows > maxRows) {
            int trackX = contentLeft + contentWidth - 4;
            int trackTop = top;
            int trackHeight = this.height - top - CONTENT_BOTTOM;
            int thumbHeight = Math.max(24, trackHeight * maxRows / totalRows);
            int maxScroll = totalRows - maxRows;
            int thumbTop = trackTop + (trackHeight - thumbHeight) * scrollRow / maxScroll;
            graphics.fill(trackX, trackTop, trackX + 2, trackTop + trackHeight, UiTheme.BORDER);
            graphics.fill(trackX - 1, thumbTop, trackX + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
        }
    }

    private void renderSidebar(GuiGraphics graphics, double opacity) {
        int sidebarRight = 12 + sidebarWidth;
        UiShape.rounded(graphics, 8, 58, sidebarRight, this.height - 10,
                MenuScale.withAlpha(UiTheme.SIDEBAR, opacity), 6);
        graphics.fill(sidebarRight - 1, 58, sidebarRight, this.height - 10, UiTheme.BORDER);
        graphics.fill(20, 72, 48, 100, UiTheme.CARD_HOVER);
        graphics.fill(27, 78, 41, 90, UiTheme.TEXT_SECONDARY);
        graphics.fill(24, 92, 44, 96, UiTheme.TEXT_SECONDARY);
        UiText.drawTracked(graphics, this.font, "HUD PROFILE", 58, 76, UiTheme.TEXT, 1);
        graphics.drawString(this.font, trim(TansClient.hudProfiles().activeProfile(), 18),
                58, 90, UiTheme.TEXT_MUTED, false);
        graphics.fill(20, 112, sidebarRight - 12, 113, UiTheme.BORDER);
        graphics.drawString(this.font, "CONFIGURATION", 20, this.height - 134,
                UiTheme.TEXT_MUTED, false);
    }

    private static int surfaceColor(double opacity) {
        return MenuScale.withAlpha(UiTheme.CARD, Math.min(0.9, opacity + 0.18));
    }

    private void renderSettings(GuiGraphics graphics) {
        graphics.drawString(this.font, "Module settings", contentLeft, 74, UiTheme.TEXT);
        graphics.drawString(this.font, "The menu key can also be changed from Minecraft's Controls screen.",
            contentLeft, 96, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, "Current HUD scale: "
                + String.format(Locale.ROOT, "%.1f", TansClient.preferences().globalHudScale().value()),
                contentLeft, 310, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, "Enabled by default; blocks optional features that may conflict with server rules.",
                contentLeft, 332, UiTheme.TEXT_MUTED);
    }

    private void renderWaypoints(GuiGraphics graphics) {
        graphics.drawString(this.font, "Waypoints", contentLeft, 74, UiTheme.TEXT);
        List<Waypoint> waypoints = TansClient.waypoints().all();
        if (waypoints.isEmpty()) {
            graphics.drawString(this.font, "No waypoints yet. Add one while in a world.",
                    contentLeft, 112, UiTheme.TEXT_SECONDARY);
            return;
        }
        int top = 112;
        int rowHeight = 42;
        int first = Math.min(waypoints.size(), waypointScroll);
        int end = Math.min(waypoints.size(), first + visibleWaypointRows());
        String previousGroup = "";
        WaypointStore.Context currentContext = WaypointStore.currentContext(Minecraft.getInstance()).orElse(null);
        for (int index = first; index < end; index++) {
            Waypoint waypoint = waypoints.get(index);
            int rowY = top + (index - first) * rowHeight;
            String group = waypoint.worldId() + "|" + waypoint.dimensionId();
            graphics.fill(contentLeft, rowY, this.width - 20, rowY + rowHeight - 4,
                    surfaceColor(TansClient.preferences().menuOpacity().value()));
            if (!group.equals(previousGroup)) {
                graphics.drawString(this.font, trim(waypoint.worldId() + "  /  " + waypoint.dimensionId(), 72),
                        contentLeft + 10, rowY + 3, 0xFF8F98A6);
                previousGroup = group;
            }
            graphics.fill(contentLeft + 10, rowY + 21, contentLeft + 17, rowY + 28, waypoint.color());
            graphics.drawString(this.font, trimToWidth(waypoint.name(), 230),
                    contentLeft + 24, rowY + 18, 0xFFF2F3F6);
            String location = waypoint.x() + ", " + waypoint.y() + ", " + waypoint.z();
            String navigation = currentContext != null
                    && currentContext.worldId().equals(waypoint.worldId())
                    && currentContext.dimensionId().equals(waypoint.dimensionId())
                    ? navigationInfo(waypoint, Minecraft.getInstance())
                    : "Other world/dimension";
            graphics.drawString(this.font, location + "  -  " + navigation,
                    contentLeft + 264, rowY + 18, UiTheme.TEXT_SECONDARY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (selectedTab == Tab.MODS && !filteredModules.isEmpty()) {
            int contentWidth = this.width - contentLeft - 28;
            int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
            int maxRows = Math.max(1, (this.height - CONTENT_TOP - CONTENT_BOTTOM + CARD_GAP)
                    / (CARD_HEIGHT + CARD_GAP));
            int totalRows = (filteredModules.size() + columns - 1) / columns;
            int steps = CursorScrollModule.instance() != null
                    && CursorScrollModule.instance().isEnabled()
                    ? CursorScrollModule.instance().scrollSteps(verticalAmount)
                    : 1;
            scrollRow = Math.max(0, Math.min(totalRows - maxRows,
                    scrollRow + (verticalAmount < 0 ? steps : -steps)));
            refreshCards();
            return true;
        }
        if (selectedTab == Tab.WAYPOINTS) {
            int maximum = Math.max(0, TansClient.waypoints().all().size() - visibleWaypointRows());
            waypointScroll = Math.max(0, Math.min(maximum, waypointScroll + (verticalAmount < 0 ? 1 : -1)));
            updateWaypointWidgets();
            return true;
        }
        return super.mouseScrolled(
                MenuScale.mapX(mouseX, this.width),
                MenuScale.mapY(mouseY, this.height),
                horizontalAmount,
                verticalAmount
        );
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(MenuScale.mapX(mouseX, this.width), MenuScale.mapY(mouseY, this.height));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (selectedTab == Tab.MODS && isScrollbarX(mapped.x())
                && mapped.y() >= CONTENT_TOP && mapped.y() <= this.height - CONTENT_BOTTOM) {
            draggingScrollbar = true;
            updateScrollFromY(mapped.y());
            return true;
        }
        return super.mouseClicked(mapped, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScrollbar = false;
        return super.mouseReleased(MenuScale.map(event, this.width, this.height));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (draggingScrollbar) {
            updateScrollFromY(mapped.y());
            return true;
        }
        return super.mouseDragged(
                mapped,
                dragX / MenuScale.valueX(),
                dragY / MenuScale.valueY()
        );
    }

    private boolean isScrollbarX(double x) {
        return x >= this.width - 34 && x <= this.width - 18;
    }

    private void updateScrollFromY(double y) {
        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int maxRows = Math.max(1, (this.height - CONTENT_TOP - CONTENT_BOTTOM + CARD_GAP)
                / (CARD_HEIGHT + CARD_GAP));
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        int maximum = Math.max(0, totalRows - maxRows);
        double progress = (y - CONTENT_TOP) / Math.max(1, this.height - CONTENT_TOP - CONTENT_BOTTOM);
        scrollRow = Math.max(0, Math.min(maximum, (int) Math.round(progress * maximum)));
        refreshCards();
    }

    @Override
    public void onClose() {
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    void showTab(Tab tab) {
        if (selectedTab == tab) {
            return;
        }
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, tab));
    }

    private void selectTab(Tab tab) {
        showTab(tab);
    }

    private void refreshWaypointScreen() {
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.WAYPOINTS));
    }

    private void updateWaypointWidgets() {
        List<Waypoint> waypoints = TansClient.waypoints().all();
        int start = Math.min(waypoints.size(), waypointScroll);
        int end = Math.min(waypoints.size(), start + visibleWaypointRows());
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            WaypointWidgets widgets = waypointWidgets.get(waypoint.id());
            if (widgets == null) {
                continue;
            }
            boolean visible = index >= start && index < end;
            widgets.rename.visible = visible;
            widgets.color.visible = visible;
            widgets.icon.visible = visible;
            widgets.delete.visible = visible;
            if (visible) {
                int y = 112 + (index - start) * 42 + 17;
                int right = this.width - 32;
                widgets.rename.setPosition(right - 202, y);
                widgets.color.setPosition(right - 132, y);
                widgets.icon.setPosition(right - 270, y);
                widgets.delete.setPosition(right - 68, y);
            }
        }
    }

    private int visibleWaypointRows() {
        return Math.max(1, (this.height - 166) / 42);
    }

    private void refreshCards() {
        filteredModules.clear();
        String query = searchText.toLowerCase(Locale.ROOT).trim();
        for (Module module : modules.all()) {
            if (!matchesFilter(module) || (!query.isEmpty()
                    && !module.name().toLowerCase(Locale.ROOT).contains(query)
                    && !module.description().toLowerCase(Locale.ROOT).contains(query))) {
                continue;
            }
            filteredModules.add(module);
        }
        Comparator<Module> comparator = Comparator
                .comparing((Module module) -> !module.isFavorite())
                .thenComparing(module -> sortByCategory ? module.category().ordinal() : 0)
                .thenComparing(Module::name, String.CASE_INSENSITIVE_ORDER);
        filteredModules.sort(comparator);

        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int maxRows = Math.max(1, (this.height - CONTENT_TOP - CONTENT_BOTTOM + CARD_GAP)
                / (CARD_HEIGHT + CARD_GAP));
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        scrollRow = Math.max(0, Math.min(scrollRow, Math.max(0, totalRows - maxRows)));
        updateCardWidgets(columns, maxRows);
    }

    private void updateCardWidgets(int columns, int maxRows) {
        int contentWidth = this.width - contentLeft - 28;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int start = Math.min(filteredModules.size(), scrollRow * columns);
        int end = Math.min(filteredModules.size(), (scrollRow + maxRows) * columns);
        for (CardWidgets widgets : cardWidgets.values()) {
            int index = filteredModules.indexOf(widgets.module);
            boolean visible = index >= start && index < end;
            widgets.status.visible = visible;
            widgets.options.visible = visible;
            widgets.gear.visible = visible;
            widgets.favorite.visible = visible;
            widgets.status.active = visible && !widgets.module.isLocked();
            widgets.options.active = visible && !widgets.module.isLocked();
            widgets.gear.active = visible && !widgets.module.isLocked();
            widgets.status.setMessage(Component.literal(statusText(widgets.module)));
            widgets.favorite.setMessage(Component.literal(widgets.module.isFavorite() ? "★" : "☆"));
            if (visible) {
                int visibleIndex = index - start;
                int column = visibleIndex % columns;
                int row = visibleIndex / columns;
                int left = contentLeft + column * (cardWidth + CARD_GAP);
                int cardTop = CONTENT_TOP + row * (CARD_HEIGHT + CARD_GAP);
                widgets.options.setPosition(left + 10, cardTop + 128);
                widgets.options.setWidth(Math.max(60, cardWidth - 50));
                widgets.gear.setPosition(left + cardWidth - 34, cardTop + 128);
                widgets.status.setPosition(left + 10, cardTop + 154);
                widgets.status.setWidth(cardWidth - 20);
                widgets.favorite.setPosition(left + 8, cardTop + 7);
            }
        }
    }

    private boolean matchesFilter(Module module) {
        return switch (selectedFilter) {
            case "ALL" -> true;
            case "HUD" -> module.category() == ModuleCategory.HUD || module.category() == ModuleCategory.SERVER;
            case "PVP" -> module.category() == ModuleCategory.COMBAT
                    || COMBAT_FILTER_IDS.contains(module.id());
            case "UTILITY" -> module.category() == ModuleCategory.UTILITY
                    || module.category() == ModuleCategory.MECHANIC;
            case "VISUAL" -> module.category() == ModuleCategory.VISUAL;
            case "PERF" -> module.category() == ModuleCategory.PERFORMANCE
                    || module.id().equals("particle-changer");
            case "FAV" -> module.isFavorite();
            default -> false;
        };
    }

    private static String moduleCategoryLabel(Module module) {
        if (module.category() == ModuleCategory.COMBAT
                || COMBAT_FILTER_IDS.contains(module.id())) {
            return "COMBAT / PVP";
        }
        if (module.category() == ModuleCategory.SERVER) {
            return "HUD / SERVER";
        }
        if (module.category() == ModuleCategory.MECHANIC) {
            return "UTILITY";
        }
        if (module.id().equals("particle-changer")) {
            return "VISUAL / PERFORMANCE";
        }
        return module.category().name();
    }

    private static String statusText(Module module) {
        if (module.isLocked()) {
            return "LOCKED";
        }
        return module.isEnabled() ? "ENABLED" : "DISABLED";
    }

    private static String hudEditModeLabel() {
        return "HUD edit mode: " + (TansClient.preferences().hudEditMode().value() ? "On" : "Off");
    }

    private static String serverCompatibleModeLabel() {
        return "Server-compatible mode: "
                + (TansClient.preferences().serverCompatibleMode().value() ? "On" : "Off");
    }

    private static String themeColorText() {
        return String.format(Locale.ROOT, "Theme color: #%08X", TansClient.preferences().themeColor().value());
    }

    private static String menuScaleText(String direction) {
        return "Menu size " + direction + " (" + String.format(Locale.ROOT, "%.2f",
                TansClient.preferences().menuScale().value()) + ")";
    }

    private static String menuOpacityText(String direction) {
        return "Menu opacity " + direction + " (" + String.format(Locale.ROOT, "%.0f%%",
                TansClient.preferences().menuOpacity().value() * 100.0) + ")";
    }

    private static void cycleThemeColor() {
        int[] colors = {0xFFB8A7E8, 0xFF8F9DAF, 0xFF7FAF9A, 0xFFC09B72, 0xFFCA7F7F};
        int current = TansClient.preferences().themeColor().value();
        for (int index = 0; index < colors.length; index++) {
            if (colors[index] == current) {
                TansClient.preferences().themeColor().setValue(colors[(index + 1) % colors.length]);
                return;
            }
        }
        TansClient.preferences().themeColor().setValue(colors[0]);
    }

    private String trimToWidth(String text, int width) {
        if (this.font.width(text) <= width) {
            return text;
        }
        String shortened = text;
        while (!shortened.isEmpty() && this.font.width(shortened + "...") > width) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 1) + "...";
    }

    private static int nextWaypointColor(int current) {
        int[] colors = {0xFFB8A7E8, 0xFF72C99B, 0xFFE3B341, 0xFFEA6A6A, 0xFF6EB9E8, 0xFFF0F0F2};
        for (int index = 0; index < colors.length; index++) {
            if (colors[index] == current) {
                return colors[(index + 1) % colors.length];
            }
        }
        return colors[0];
    }

    private static String nextWaypointIcon(String current) {
        List<String> icons = List.of("star", "skull", "flag", "diamond");
        int index = icons.indexOf(current);
        return icons.get((index + 1) % icons.size());
    }

    private static String navigationInfo(Waypoint waypoint, Minecraft client) {
        if (client.player == null) {
            return "Player unavailable";
        }
        double dx = waypoint.x() + 0.5 - client.player.getX();
        double dy = waypoint.y() - client.player.getY();
        double dz = waypoint.z() + 0.5 - client.player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        String[] directions = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        double bearing = Math.toDegrees(Math.atan2(dx, -dz));
        int directionIndex = Math.floorMod((int) Math.round((bearing + 22.5) / 45.0), directions.length);
        return String.format(Locale.ROOT, "%.1fm %s", distance, directions[directionIndex]);
    }

    enum Tab {
        MODS("MODS"),
        SETTINGS("SETTINGS"),
        PROFILES("PROFILES"),
        THEME("THEME"),
        WAYPOINTS("WAYPOINTS");

        private final String title;

        Tab(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }
    }

    private static final class ModuleStatusButton extends Button {
        private final Module module;

        private ModuleStatusButton(Module module, OnPress onPress) {
            super(0, 0, 78, 18, Component.literal(statusText(module)), onPress, DEFAULT_NARRATION);
            this.module = module;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int fill = module.isLocked() ? UiTheme.LOCKED
                    : module.isEnabled() ? UiTheme.SUCCESS : UiTheme.DANGER;
            if (isHoveredOrFocused()) {
                fill = module.isLocked() ? 0xFF858B96
                        : module.isEnabled() ? 0xFF2EA274 : 0xFFBE3458;
            }
            graphics.fill(getX(), getY(), getX() + width, getY() + height, fill);
            graphics.fill(getX(), getY(), getX() + width, getY() + 1, 0x66FFFFFF);
            graphics.drawCenteredString(
                    Minecraft.getInstance().font,
                    getMessage(),
                    getX() + width / 2,
                    getY() + (height - Minecraft.getInstance().font.lineHeight) / 2,
                    UiTheme.TEXT
            );
        }
    }

    private static final class ModuleIconButton extends Button {
        private final Module module;
        private final boolean favorite;

        private ModuleIconButton(Module module, boolean favorite, OnPress onPress) {
            super(0, 0, 24, 22, Component.literal(
                    (favorite ? "Favorite " : "Open settings for ") + module.name()),
                    onPress, DEFAULT_NARRATION);
            this.module = module;
            this.favorite = favorite;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int fill = isHoveredOrFocused() ? UiTheme.CARD_HOVER : 0xAA171B23;
            graphics.fill(getX(), getY(), getX() + width, getY() + height, fill);
            graphics.fill(getX(), getY(), getX() + width, getY() + 1,
                    isFocused() ? UiTheme.ACCENT : UiTheme.BORDER);
            if (favorite) {
                IconTexture.drawStar(graphics, getX() + width / 2, getY() + height / 2,
                        module.isFavorite());
            } else {
                IconTexture.drawGear(graphics, getX() + width / 2, getY() + height / 2, 12);
            }
        }
    }

    private record CardWidgets(Module module, Button status, Button options, Button gear, Button favorite) {}

    private int waypointScroll;

    private record WaypointWidgets(Waypoint waypoint, Button rename, Button color, Button icon, Button delete) {}
}
