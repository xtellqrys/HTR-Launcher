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
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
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
    private static final int CARD_HEIGHT = 112;
    private static final int CARD_GAP = 12;
    private static final int CONTENT_TOP = 118;
    private static final int CONTENT_BOTTOM = 18;
    private static final int TAB_CONTENT_TOP = 64;
    private static final int TAB_CONTENT_BOTTOM = 20;
    private static final Set<String> COMBAT_FILTER_IDS =
            Set.of("reach-display", "cooldowns", "attack-indicator");

    private final Screen parent;
    private final ModuleManager modules;
    private final Runnable save;
    private final Map<Module, CardWidgets> cardWidgets = new LinkedHashMap<>();
    private final Map<Module, String> moduleTitles = new LinkedHashMap<>();
    private final Map<Module, String> moduleDescriptions = new LinkedHashMap<>();
    private final Map<Module, Integer> filteredModuleIndices = new LinkedHashMap<>();
    private final Map<String, WaypointWidgets> waypointWidgets = new LinkedHashMap<>();
    private final List<Module> filteredModules = new ArrayList<>();
    private final List<WidgetPosition> tabWidgets = new ArrayList<>();
    private int sidebarWidth = 230;
    private int contentLeft = 250;
    private Tab selectedTab;
    private String selectedFilter = "ALL";
    private String searchText = "";
    private int scrollRow;
    private double displayedScrollRow;
    private long lastScrollFrameNanos;
    private boolean sortByCategory;
    private EditBox searchBox;
    private Button serverCompatibleModeButton;
    private Button sidebarEditHud;
    private Button sidebarExport;
    private Button sidebarImport;
    private boolean draggingScrollbar;
    private String statusMessage = "";
    private int tabContentScroll;
    private int tabContentMaxScroll;
    private int tabContentHeight;
    private int settingsIntroY;
    private int settingsScaleLabelY;
    private int settingsMenuSummaryY;
    private int settingsOpacitySummaryY;
    private int settingsServerDescriptionY;
    private int profilesListY;
    private int themeDescriptionY;
    private int themeOverrideDescriptionY;
    private int waypointDescriptionY;
    private int waypointListY;
    private String hoveredDescription = "";

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save) {
        this(parent, modules, save, Tab.MODS);
    }

    private void renderProfiles(GuiGraphics graphics) {
        drawTabHeading(graphics, "HUD PROFILES", 74);
        drawTabParagraph(graphics,
                "Profile positions, visibility, scale, and module settings are stored independently.", 98);
        List<String> names = TansClient.hudProfiles().profileNames();
        int y = profilesListY - tabContentScroll;
        for (String name : names) {
            UiShape.rounded(graphics, contentLeft, y, this.width - 20, y + 30,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.CARD_HOVER : UiTheme.CARD, 4);
            graphics.drawString(this.font, UiTheme.text(name), contentLeft + 10, y + 10,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.TEXT : UiTheme.TEXT_SECONDARY);
            if (name.equals(TansClient.hudProfiles().activeProfile())) {
                graphics.drawString(this.font, UiTheme.text("ACTIVE"),
                        this.width - 74, y + 10, UiTheme.ACCENT);
            }
            y += 38;
        }
    }

    private void renderTheme(GuiGraphics graphics) {
        drawTabHeading(graphics, "HTR THEME", 74);
        drawTabParagraph(graphics,
                "Colors, gradients, font, corner radius, and blur availability sync from the launcher.",
                themeDescriptionY);
        drawTabParagraph(graphics,
                "The in-game editor saves a local override; reset it to follow launcher changes.",
                themeOverrideDescriptionY);
    }

    private ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save, Tab selectedTab) {
        super(UiTheme.text("HTR Client"));
        this.parent = parent;
        this.modules = Objects.requireNonNull(modules, "modules");
        this.save = Objects.requireNonNull(save, "save");
        this.selectedTab = selectedTab;
        this.sortByCategory = TansClient.preferences().moduleSortByCategory().value();
    }

    @Override
    protected void init() {
        tabContentScroll = 0;
        tabWidgets.clear();
        sidebarWidth = Math.min(
                Math.max(this.width < 760 ? 100 : 200, (int) Math.round(this.width * 0.20)),
                Math.max(88, this.width / 3)
        );
        contentLeft = sidebarWidth + 20;
        int tabGap = 4;
        int closeWidth = Math.min(76, Math.max(40, (this.width - contentLeft) / 4));
        int tabsEnd = this.width - closeWidth - 12;
        int tabsStart = contentLeft;
        int tabWidth = Math.min(92, Math.max(20, (tabsEnd - tabsStart - tabGap * 4) / 5));
        int tabsLeft = tabsStart;
        for (int index = 0; index < Tab.values().length; index++) {
            Tab tab = Tab.values()[index];
            String label = tabWidth < 28 ? switch (tab) {
                case MODS -> "M";
                case SETTINGS -> "S";
                case PROFILES -> "P";
                case THEME -> "T";
                case WAYPOINTS -> "W";
            } : tabWidth < 60 ? switch (tab) {
                case MODS -> "MODS";
                case SETTINGS -> "SET";
                case PROFILES -> "PROF";
                case THEME -> "THEME";
                case WAYPOINTS -> "WAYP";
            } : tab.title;
            addRenderableWidget(Button.builder(UiTheme.text(label), button -> selectTab(tab))
                    .bounds(tabsLeft + index * (tabWidth + tabGap), 18, tabWidth, UiTheme.CONTROL_HEIGHT)
                    .tooltip(Tooltip.create(UiTheme.text(tab.title)))
                    .build());
        }
        addRenderableWidget(Button.builder(UiTheme.text("Close"), button -> onClose())
                .bounds(this.width - closeWidth - 12, 18, closeWidth, UiTheme.CONTROL_HEIGHT)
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
        if (selectedTab != Tab.MODS) {
            initScrollableTabContent();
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

        int contentWidth = Math.max(112, this.width - contentLeft - 20);
        int sortWidth = Math.min(118, Math.max(44, contentWidth / 3));
        int searchWidth = Math.max(40, contentWidth - sortWidth - UiTheme.SPACE_2);
        searchBox = new EditBox(this.font, contentLeft, 90,
                searchWidth, UiTheme.SMALL_CONTROL_HEIGHT, Component.literal("Search modules"));
        searchBox.setHint(Component.literal("Search by name or description"));
        searchBox.setValue(searchText);
        searchBox.setResponder(value -> {
            searchText = value;
            refreshCards();
        });
        addRenderableWidget(searchBox);

        int filterX = contentLeft;
        String[] filters;
        int[] widths;
        int filterGap;
        if (contentWidth < 200) {
            filters = new String[]{"A", "N", "H", "C", "U", "V", "P", "F"};
            widths = new int[]{18, 18, 18, 18, 18, 18, 18, 18};
            filterGap = 2;
        } else if (contentWidth < 380) {
            filters = new String[]{"ALL", "NEW", "HUD", "PVP", "UTIL", "VIS", "PERF", "FAV"};
            widths = new int[]{30, 30, 30, 36, 36, 32, 36, 30};
            filterGap = 3;
        } else {
            filters = new String[]{"ALL", "NEW", "HUD", "COMBAT", "UTILITY", "VISUAL", "PERF", "FAV"};
            widths = new int[]{34, 34, 34, 56, 58, 50, 42, 34};
            filterGap = 3;
        }
        for (int index = 0; index < filters.length; index++) {
            String filter = switch (index) {
                case 0 -> "ALL";
                case 1 -> "NEW";
                case 2 -> "HUD";
                case 3 -> "COMBAT";
                case 4 -> "UTILITY";
                case 5 -> "VISUAL";
                case 6 -> "PERF";
                default -> "FAV";
            };
            addRenderableWidget(Button.builder(UiTheme.text(filters[index]), button -> {
                        selectedFilter = filter;
                        scrollRow = 0;
                        refreshCards();
                    })
                    .bounds(filterX, 66, widths[index], 20)
                    .tooltip(Tooltip.create(UiTheme.text(filter)))
                    .build());
            filterX += widths[index] + filterGap;
        }
        String sortLabel = contentWidth < 200
                ? (sortByCategory ? "CAT" : "A-Z")
                : (sortByCategory ? "Sort: Category" : "Sort: A-Z");
        addRenderableWidget(Button.builder(
                        UiTheme.text(sortLabel),
                        button -> {
                            sortByCategory = !sortByCategory;
                            TansClient.preferences().moduleSortByCategory().setValue(sortByCategory);
                            save.run();
                            String nextLabel = contentWidth < 200
                                    ? (sortByCategory ? "CAT" : "A-Z")
                                    : (sortByCategory ? "Sort: Category" : "Sort: A-Z");
                            button.setMessage(UiTheme.text(nextLabel));
                            refreshCards();
                        })
                .bounds(contentLeft + searchWidth + UiTheme.SPACE_2, 90, sortWidth, UiTheme.SMALL_CONTROL_HEIGHT)
                .build());

        cardWidgets.clear();
        moduleTitles.clear();
        moduleDescriptions.clear();
        for (Module module : modules.all()) {
            CardWidgets widgets = createCardWidgets(module);
            cardWidgets.put(module, widgets);
            addRenderableWidget(widgets.status);
            addRenderableWidget(widgets.gear);
            addRenderableWidget(widgets.favorite);
        }
        refreshCards();
    }

    private CardWidgets createCardWidgets(Module module) {
        int contentWidth = this.width - contentLeft - 20;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        moduleTitles.put(module, module.name());
        moduleDescriptions.put(module, module.description());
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
        status.setTooltip(Tooltip.create(UiTheme.text(module.description())));
        Button gear = new ModuleIconButton(module, false, button ->
                Minecraft.getInstance().setScreen(new ModuleOptionsScreen(this, module, save)));
        gear.active = !module.isLocked();
        gear.setTooltip(Tooltip.create(UiTheme.text("Open settings for " + module.name())));
        Button favorite = new ModuleIconButton(module, true, button -> {
                    module.setFavorite(!module.isFavorite());
                    save.run();
                    refreshCards();
                });
        favorite.setTooltip(Tooltip.create(UiTheme.text("Toggle favorite for " + module.name())));
        return new CardWidgets(module, status, gear, favorite);
    }

    private void initSettingsControls() {
        int left = contentLeft;
        int availableWidth = Math.max(112, this.width - contentLeft - 20);
        int pairWidth = Math.max(52, (availableWidth - UiTheme.SPACE_2) / 2);
        int y = 74 + this.font.lineHeight + UiTheme.SPACE_2;
        settingsIntroY = y;
        y += paragraphHeight("The menu key can also be changed from Minecraft's Controls screen.")
                + UiTheme.SPACE_3;
        addRenderableWidget(Button.builder(Component.literal("Manage HTR keybinds"), button ->
                        Minecraft.getInstance().setScreen(new KeybindManagerScreen(this)))
                .bounds(left, y, availableWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_3;
        addRenderableWidget(Button.builder(Component.literal("Edit HUD layout"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(left, y, pairWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal(hudEditModeLabel()), button -> {
                    var setting = TansClient.preferences().hudEditMode();
                    setting.setValue(!setting.value());
                    button.setMessage(Component.literal(hudEditModeLabel()));
                    save.run();
                })
                .bounds(left + pairWidth + UiTheme.SPACE_2, y, pairWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_3;
        settingsScaleLabelY = y;
        y += this.font.lineHeight + UiTheme.SPACE_1;
        addRenderableWidget(Button.builder(Component.literal("HUD scale -"), button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.max(setting.minimum(), setting.value() - setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left, y, pairWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("HUD scale +"), button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.min(setting.maximum(), setting.value() + setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left + pairWidth + UiTheme.SPACE_2, y, pairWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        settingsMenuSummaryY = y;
        y += this.font.lineHeight + UiTheme.SPACE_1;
        addRenderableWidget(Button.builder(UiTheme.text(menuScaleText("-")), button ->
                        adjustMenuSetting(TansClient.preferences().menuScale(), -1))
                .bounds(left, y, pairWidth, 22)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(menuScaleText("+")), button ->
                        adjustMenuSetting(TansClient.preferences().menuScale(), 1))
                .bounds(left + pairWidth + UiTheme.SPACE_2, y, pairWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        settingsOpacitySummaryY = y;
        y += this.font.lineHeight + UiTheme.SPACE_1;
        addRenderableWidget(Button.builder(UiTheme.text(menuOpacityText("-")), button ->
                        adjustMenuSetting(TansClient.preferences().menuOpacity(), -1))
                .bounds(left, y, pairWidth, 22)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(menuOpacityText("+")), button ->
                        adjustMenuSetting(TansClient.preferences().menuOpacity(), 1))
                .bounds(left + pairWidth + UiTheme.SPACE_2, y, pairWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_3;
        addRenderableWidget(Button.builder(Component.literal(themeColorText()), button -> {
                    cycleThemeColor();
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                })
                .bounds(left, y, availableWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("Customize game UI"), button ->
                        Minecraft.getInstance().setScreen(new UiPreferencesScreen(this)))
                .bounds(left, y, availableWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("Edit in-game theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(left, y, availableWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_3;
        settingsServerDescriptionY = y;
        y += paragraphHeight("Enabled by default; blocks optional features that may conflict with server rules.")
                + UiTheme.SPACE_2;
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
                .bounds(left, y, availableWidth, 22)
                .build();
        addRenderableWidget(serverCompatibleModeButton);
        y += 22 + UiTheme.SPACE_3;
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
                .bounds(left, y, availableWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("Export config"), button -> {
                    try {
                        statusMessage = "Exported to " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left, y, pairWidth, 22)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Import exported config"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        statusMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left + pairWidth + UiTheme.SPACE_2, y, pairWidth, 22)
                .build());
        y += 22 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("FPS benchmark"), button ->
                        Minecraft.getInstance().setScreen(new PerformanceBenchmarkScreen(this)))
                .bounds(left, y, availableWidth, 22)
                .build());
    }

    private int paragraphHeight(String text) {
        int maxWidth = Math.max(1, this.width - contentLeft - 32);
        return UiText.wrap(this.font, text, maxWidth, 4).size()
                * (this.font.lineHeight + UiTheme.SPACE_1);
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
        waypointDescriptionY = 74 + this.font.lineHeight + UiTheme.SPACE_2;
        int addButtonY = waypointDescriptionY + paragraphHeight("Saved locations for this world and dimension.")
                + UiTheme.SPACE_5;
        waypointListY = addButtonY + 22 + UiTheme.SPACE_3;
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
                .bounds(contentLeft, addButtonY, Math.min(190, Math.max(112, this.width - contentLeft - 20)), 22)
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
        String description = "Profile positions, visibility, scale, and module settings are stored independently.";
        int descriptionY = 74 + this.font.lineHeight + UiTheme.SPACE_2;
        int y = descriptionY + paragraphHeight(description) + UiTheme.SPACE_3;
        addRenderableWidget(Button.builder(
                        UiTheme.text(UiText.clamp(this.font,
                                "Active HUD profile: " + TansClient.hudProfiles().activeProfile(),
                                Math.max(1, this.width - contentLeft - 32))),
                        button -> {
                            List<String> names = TansClient.hudProfiles().profileNames();
                            int next = (names.indexOf(TansClient.hudProfiles().activeProfile()) + 1) % names.size();
                            TansClient.hudProfiles().select(names.get(next));
                            save.run();
                            Minecraft.getInstance().setScreen(
                                    new ModuleMenuScreen(parent, modules, save, Tab.PROFILES));
                        })
                .bounds(contentLeft, y, Math.min(250, this.width - contentLeft - 20), 24)
                .build());
        y += 24 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("Edit HUD layouts and profiles"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(contentLeft, y, Math.min(250, this.width - contentLeft - 20), 24)
                .build());
        profilesListY = y + 24 + UiTheme.SPACE_3;
    }

    private void initThemeControls() {
        String description = "Colors, gradients, font, corner radius, and blur availability sync from the launcher.";
        themeDescriptionY = 74 + this.font.lineHeight + UiTheme.SPACE_2;
        themeOverrideDescriptionY = themeDescriptionY + paragraphHeight(description) + UiTheme.SPACE_2;
        int y = themeOverrideDescriptionY
                + paragraphHeight("The in-game editor saves a local override; reset it to follow launcher changes.")
                + UiTheme.SPACE_3;
        addRenderableWidget(Button.builder(Component.literal("Edit in-game theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(contentLeft, y, Math.min(220, this.width - contentLeft - 20), 24)
                .build());
        y += 24 + UiTheme.SPACE_2;
        addRenderableWidget(Button.builder(Component.literal("Use launcher theme"), button -> {
                    try {
                        TansClient.resetThemeOverride();
                        statusMessage = "Launcher theme restored.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not restore launcher theme: " + error.getMessage();
                    }
                })
                .bounds(contentLeft, y, Math.min(220, this.width - contentLeft - 20), 24)
                .build());
    }

    private void initScrollableTabContent() {
        tabWidgets.clear();
        int contentBottom = Math.max(TAB_CONTENT_TOP + 1, this.height - TAB_CONTENT_BOTTOM);
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget
                    && widget.getX() >= contentLeft
                    && widget.getY() >= TAB_CONTENT_TOP) {
                tabWidgets.add(new WidgetPosition(widget, widget.getY()));
            }
        }

        tabContentHeight = switch (selectedTab) {
            case SETTINGS -> tabWidgets.stream().mapToInt(position ->
                    position.baseY() + position.widget().getHeight()).max().orElse(TAB_CONTENT_TOP);
            case PROFILES -> profilesListY + TansClient.hudProfiles().profileNames().size() * 38;
            case THEME -> tabWidgets.stream().mapToInt(position ->
                    position.baseY() + position.widget().getHeight()).max().orElse(TAB_CONTENT_TOP);
            case WAYPOINTS -> waypointListY
                    + TansClient.waypoints().all().size() * waypointRowHeight();
            case MODS -> contentBottom;
        };
        for (WidgetPosition position : tabWidgets) {
            tabContentHeight = Math.max(tabContentHeight, position.baseY() + position.widget().getHeight());
        }
        tabContentMaxScroll = Math.max(0, tabContentHeight - (contentBottom - TAB_CONTENT_TOP));
        tabContentScroll = Math.min(tabContentScroll, tabContentMaxScroll);
        updateScrollableTabWidgets();
    }

    private void updateScrollableTabWidgets() {
        int contentBottom = this.height - TAB_CONTENT_BOTTOM;
        for (WidgetPosition position : tabWidgets) {
            int y = position.baseY() - tabContentScroll;
            position.widget().setY(y);
            position.widget().visible = y >= TAB_CONTENT_TOP
                    && y + position.widget().getHeight() <= contentBottom;
        }
    }

    private void drawTabHeading(GuiGraphics graphics, String text, int y) {
        graphics.drawString(this.font, UiTheme.text(text), contentLeft, y - tabContentScroll, UiTheme.TEXT);
    }

    private void drawTabParagraph(GuiGraphics graphics, String text, int y) {
        int maxWidth = Math.max(1, this.width - contentLeft - 32);
        List<String> lines = UiText.wrap(this.font, text, maxWidth, 4);
        for (int index = 0; index < lines.size(); index++) {
            graphics.drawString(this.font, UiTheme.text(lines.get(index)), contentLeft,
                    y + index * (this.font.lineHeight + UiTheme.SPACE_1) - tabContentScroll,
                    UiTheme.TEXT_SECONDARY);
        }
    }

    private void renderTabContentScrollbar(GuiGraphics graphics) {
        if (tabContentMaxScroll <= 0) {
            return;
        }
        int left = this.width - 12;
        int top = TAB_CONTENT_TOP;
        int trackHeight = this.height - TAB_CONTENT_TOP - TAB_CONTENT_BOTTOM;
        int thumbHeight = Math.max(20, trackHeight * trackHeight / tabContentHeight);
        int thumbTop = top + (trackHeight - thumbHeight) * tabContentScroll / tabContentMaxScroll;
        graphics.fill(left, top, left + 2, top + trackHeight, UiTheme.BORDER);
        graphics.fill(left - 1, thumbTop, left + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        double opacity = TansClient.preferences().menuOpacity().value();
        int mappedMouseX = (int) Math.round(MenuScale.mapX(mouseX, this.width));
        int mappedMouseY = (int) Math.round(MenuScale.mapY(mouseY, this.height));
        graphics.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);
        MenuScale.push(graphics, this.width, this.height);
        UiShape.rounded(graphics, 0, 0, this.width, this.height, UiTheme.BORDER, 8);
        UiShape.rounded(graphics, 1, 1, this.width - 1, this.height - 1,
                MenuScale.withAlpha(UiTheme.PANEL, opacity), 7);
        UiShape.rounded(graphics, 1, 1, this.width - 1, 54,
                MenuScale.withAlpha(UiTheme.HEADER, opacity), 7);
        graphics.fill(1, 53, this.width - 1, 54, TansClient.preferences().themeColor().value());
        UiText.drawTracked(graphics, this.font, "HTR CLIENT", 20, 24, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text("MODULE LIBRARY"), 20, 39, UiTheme.TEXT_MUTED, false);

        renderSidebar(graphics, opacity);
        if (selectedTab == Tab.MODS) {
            renderModuleCards(graphics, mappedMouseX, mappedMouseY);
        } else {
            graphics.enableScissor(contentLeft, TAB_CONTENT_TOP,
                    Math.max(contentLeft + 1, this.width - 16), this.height - TAB_CONTENT_BOTTOM);
            if (selectedTab == Tab.SETTINGS) {
                renderSettings(graphics);
            } else if (selectedTab == Tab.WAYPOINTS) {
                renderWaypoints(graphics);
            } else if (selectedTab == Tab.PROFILES) {
                renderProfiles(graphics);
            } else {
                renderTheme(graphics);
            }
            graphics.disableScissor();
            renderTabContentScrollbar(graphics);
        }

        if (!statusMessage.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font,
                            statusMessage, Math.max(1, this.width - contentLeft - 24))),
                    contentLeft, this.height - 18,
                    statusMessage.startsWith("Could not") ? 0xFFFF7777 : UiTheme.TEXT_SECONDARY, false);
        }
        super.render(
                graphics,
                mappedMouseX,
                mappedMouseY,
                delta
        );
        if (!hoveredDescription.isBlank()) {
            graphics.renderTooltip(
                    this.font,
                    List.of(ClientTooltipComponent.create(UiTheme.text(hoveredDescription).getVisualOrderText())),
                    mappedMouseX,
                    mappedMouseY,
                    DefaultTooltipPositioner.INSTANCE,
                    null
            );
        }
        MenuScale.pop(graphics);
    }

    private void renderModuleCards(GuiGraphics graphics, int mouseX, int mouseY) {
        hoveredDescription = "";
        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int top = CONTENT_TOP;
        int maxRows = Math.max(1, (this.height - top - CONTENT_BOTTOM + CARD_GAP) / (CARD_HEIGHT + CARD_GAP));
        animateCardScroll();
        updateCardWidgets(columns, maxRows);
        int firstRow = (int) Math.floor(displayedScrollRow);
        int start = Math.min(filteredModules.size(), firstRow * columns);
        int end = Math.min(filteredModules.size(),
                (int) Math.ceil((displayedScrollRow + maxRows) * columns));

        graphics.enableScissor(contentLeft, top, this.width - 16, this.height - CONTENT_BOTTOM);
        for (int index = start; index < end; index++) {
            Module module = filteredModules.get(index);
            int rowIndex = index / columns;
            int column = index % columns;
            int left = contentLeft + column * (cardWidth + CARD_GAP);
            int cardTop = top + (int) Math.round((rowIndex - displayedScrollRow) * (CARD_HEIGHT + CARD_GAP));
            boolean hovered = mouseX >= left && mouseX < left + cardWidth
                    && mouseY >= cardTop && mouseY < cardTop + CARD_HEIGHT;
            if (hovered && mouseX >= textLeftOffset(left) && mouseX < left + cardWidth - 34
                    && mouseY >= cardTop + 34 && mouseY < cardTop + 54) {
                hoveredDescription = module.description();
            }
            UiShape.rounded(graphics, left, cardTop, left + cardWidth, cardTop + CARD_HEIGHT,
                    hovered ? UiTheme.CARD_HOVER : UiTheme.CARD, UiTheme.RADIUS_LARGE);
            graphics.fill(left, cardTop, left + cardWidth, cardTop + 1,
                    module.isEnabled() ? UiTheme.SUCCESS : UiTheme.BORDER);
            int iconSize = 24;
            IconTexture.drawModule(graphics, module.id(), left + 24, cardTop + 48, iconSize);
            int textLeft = left + 48;
            int textWidth = Math.max(1, cardWidth - 60);
            int titleWidth = Math.max(1, cardWidth - (module.isNew() ? 116 : 88));
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font,
                            moduleTitles.getOrDefault(module, module.name()), titleWidth)),
                    textLeft, cardTop + 17, UiTheme.TEXT);
            if (module.isNew()) {
                UiShape.rounded(graphics, left + cardWidth - 68, cardTop + 8,
                        left + cardWidth - 34, cardTop + 22, UiTheme.CARD_HOVER, UiTheme.RADIUS_SMALL);
                UiText.drawTrackedCentered(graphics, this.font, "NEW", left + cardWidth - 51,
                        cardTop + 11, UiTheme.ACCENT, 0);
            }
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font,
                            moduleDescriptions.getOrDefault(module, module.description()), textWidth)),
                    textLeft, cardTop + 38, UiTheme.TEXT_SECONDARY);
            String category = UiText.clamp(this.font, moduleCategoryLabel(module), textWidth - 8);
            int categoryWidth = this.font.width(UiTheme.text(category)) + UiTheme.SPACE_2;
            UiShape.rounded(graphics, textLeft, cardTop + 52, textLeft + categoryWidth, cardTop + 70,
                    UiTheme.SIDEBAR, UiTheme.RADIUS_SMALL);
            graphics.drawString(this.font, UiTheme.text(category), textLeft + UiTheme.SPACE_1,
                    cardTop + 57, UiTheme.TEXT_MUTED);
        }
        graphics.disableScissor();

        if (filteredModules.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text("No modules match this search."),
                    contentLeft + contentWidth / 2, this.height / 2, UiTheme.TEXT_SECONDARY);
        }
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        if (totalRows > maxRows) {
            int trackX = contentLeft + contentWidth - 4;
            int trackTop = top;
            int trackHeight = this.height - top - CONTENT_BOTTOM;
            int thumbHeight = Math.max(24, trackHeight * maxRows / totalRows);
            int maxScroll = totalRows - maxRows;
            int thumbTop = trackTop + (int) Math.round(
                    (trackHeight - thumbHeight) * displayedScrollRow / maxScroll);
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
        UiText.drawTracked(graphics, this.font, sidebarWidth < 120 ? "HUD" : "HUD PROFILE",
                58, 76, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font,
                        TansClient.hudProfiles().activeProfile(), Math.max(1, sidebarWidth - 70))),
                58, 90, UiTheme.TEXT_MUTED, false);
        graphics.fill(20, 112, sidebarRight - 12, 113, UiTheme.BORDER);
        graphics.drawString(this.font, UiTheme.text(sidebarWidth < 140 ? "CONFIG" : "CONFIGURATION"),
                20, Math.max(118, this.height - 134), UiTheme.TEXT_MUTED, false);
    }

    private static int surfaceColor(double opacity) {
        return MenuScale.withAlpha(UiTheme.CARD, Math.min(0.9, opacity + 0.18));
    }

    private void renderSettings(GuiGraphics graphics) {
        drawTabHeading(graphics, "MODULE SETTINGS", 74);
        drawTabParagraph(graphics,
                "The menu key can also be changed from Minecraft's Controls screen.", settingsIntroY);
        graphics.drawString(this.font, UiTheme.text("Current HUD scale: "
                        + String.format(Locale.ROOT, "%.1f", TansClient.preferences().globalHudScale().value())),
                contentLeft, settingsScaleLabelY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text("Menu size: "
                        + String.format(Locale.ROOT, "%.2f", TansClient.preferences().menuScale().value())),
                contentLeft, settingsMenuSummaryY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text("Menu opacity: "
                        + String.format(Locale.ROOT, "%.0f%%",
                                TansClient.preferences().menuOpacity().value() * 100.0)),
                contentLeft, settingsOpacitySummaryY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        drawTabParagraph(graphics,
                "Enabled by default; blocks optional features that may conflict with server rules.",
                settingsServerDescriptionY);
    }

    private void renderWaypoints(GuiGraphics graphics) {
        drawTabHeading(graphics, "WAYPOINTS", 74);
        drawTabParagraph(graphics, "Saved locations for this world and dimension.",
                waypointDescriptionY);
        List<Waypoint> waypoints = TansClient.waypoints().all();
        if (waypoints.isEmpty()) {
            drawTabParagraph(graphics, "No waypoints yet. Add one while in a world.", waypointListY);
            return;
        }
        int top = waypointListY - tabContentScroll;
        int rowHeight = waypointRowHeight();
        int contentWidth = Math.max(1, this.width - contentLeft - 20);
        int actionLeft = waypointActionLeft();
        String previousGroup = "";
        WaypointStore.Context currentContext = WaypointStore.currentContext(Minecraft.getInstance()).orElse(null);
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            int rowY = top + index * rowHeight;
            String group = waypoint.worldId() + "|" + waypoint.dimensionId();
            graphics.fill(contentLeft, rowY, this.width - 20, rowY + rowHeight - 4,
                    surfaceColor(TansClient.preferences().menuOpacity().value()));
            if (!group.equals(previousGroup)) {
                graphics.drawString(this.font,
                        UiTheme.text(trimToWidth(waypoint.worldId() + "  /  " + waypoint.dimensionId(),
                                contentWidth - 20)),
                        contentLeft + 10, rowY + 3, 0xFF8F98A6);
                previousGroup = group;
            }
            graphics.fill(contentLeft + 10, rowY + 21, contentLeft + 17, rowY + 28, waypoint.color());
            graphics.drawString(this.font, UiTheme.text(trimToWidth(waypoint.name(),
                            Math.max(1, rowHeight > 42 ? contentWidth - 48 : actionLeft - contentLeft - 32))),
                    contentLeft + 24, rowY + 18, UiTheme.TEXT);
            String location = waypoint.x() + ", " + waypoint.y() + ", " + waypoint.z();
            String navigation = currentContext != null
                    && currentContext.worldId().equals(waypoint.worldId())
                    && currentContext.dimensionId().equals(waypoint.dimensionId())
                    ? navigationInfo(waypoint, Minecraft.getInstance())
                    : "Other world/dimension";
            if (rowHeight > 42) {
                graphics.drawString(this.font, UiTheme.text(trimToWidth(location + "  -  " + navigation,
                                contentWidth - 48)),
                        contentLeft + 24, rowY + 29, UiTheme.TEXT_SECONDARY);
            } else if (actionLeft > contentLeft + 264) {
                graphics.drawString(this.font,
                        UiTheme.text(trimToWidth(location + "  -  " + navigation,
                                actionLeft - contentLeft - 272)),
                        contentLeft + 264, rowY + 18, UiTheme.TEXT_SECONDARY);
            }
        }
    }

    private int waypointRowHeight() {
        return this.width - contentLeft - 20 < 430 ? 64 : 42;
    }

    private int waypointActionLeft() {
        int availableWidth = Math.max(168, this.width - contentLeft - 36);
        int groupWidth = Math.min(242, availableWidth);
        return Math.max(contentLeft + 4, this.width - 24 - groupWidth);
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
            updateCardWidgets(columns, maxRows);
            return true;
        }
        if (selectedTab != Tab.MODS && tabContentMaxScroll > 0) {
            tabContentScroll = Math.max(0, Math.min(tabContentMaxScroll,
                    tabContentScroll + (verticalAmount < 0 ? 28 : -28)));
            updateScrollableTabWidgets();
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
        int top = selectedTab == Tab.MODS ? CONTENT_TOP : TAB_CONTENT_TOP;
        int bottom = selectedTab == Tab.MODS
                ? this.height - CONTENT_BOTTOM
                : this.height - TAB_CONTENT_BOTTOM;
        if (isScrollbarX(mapped.x()) && mapped.y() >= top && mapped.y() <= bottom
                && (selectedTab == Tab.MODS || tabContentMaxScroll > 0)) {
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
        return selectedTab == Tab.MODS
                ? x >= this.width - 34 && x <= this.width - 18
                : x >= this.width - 16 && x <= this.width - 4;
    }

    private void updateScrollFromY(double y) {
        if (selectedTab != Tab.MODS) {
            int trackTop = TAB_CONTENT_TOP;
            int trackHeight = this.height - TAB_CONTENT_TOP - TAB_CONTENT_BOTTOM;
            double progress = (y - trackTop) / Math.max(1, trackHeight);
            tabContentScroll = Math.max(0, Math.min(tabContentMaxScroll,
                    (int) Math.round(progress * tabContentMaxScroll)));
            updateScrollableTabWidgets();
            return;
        }
        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int maxRows = Math.max(1, (this.height - CONTENT_TOP - CONTENT_BOTTOM + CARD_GAP)
                / (CARD_HEIGHT + CARD_GAP));
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        int maximum = Math.max(0, totalRows - maxRows);
        double progress = (y - CONTENT_TOP) / Math.max(1, this.height - CONTENT_TOP - CONTENT_BOTTOM);
        scrollRow = Math.max(0, Math.min(maximum, (int) Math.round(progress * maximum)));
        updateCardWidgets(columns, maxRows);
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
        int rowHeight = waypointRowHeight();
        int groupWidth = Math.min(242, Math.max(168, this.width - contentLeft - 36));
        int buttonWidth = (groupWidth - UiTheme.SPACE_1 * 3) / 4;
        int actionLeft = waypointActionLeft();
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            WaypointWidgets widgets = waypointWidgets.get(waypoint.id());
            if (widgets == null) {
                continue;
            }
            int y = waypointListY + index * rowHeight
                    + (rowHeight > 42 ? 38 : 17) - tabContentScroll;
            widgets.rename.setPosition(actionLeft, y);
            widgets.color.setPosition(actionLeft + buttonWidth + UiTheme.SPACE_1, y);
            widgets.icon.setPosition(actionLeft + (buttonWidth + UiTheme.SPACE_1) * 2, y);
            widgets.delete.setPosition(actionLeft + (buttonWidth + UiTheme.SPACE_1) * 3, y);
            widgets.rename.setWidth(buttonWidth);
            widgets.color.setWidth(buttonWidth);
            widgets.icon.setWidth(buttonWidth);
            widgets.delete.setWidth(buttonWidth);
            widgets.rename.visible = true;
            widgets.color.visible = true;
            widgets.icon.visible = true;
            widgets.delete.visible = true;
        }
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
        filteredModuleIndices.clear();
        for (int index = 0; index < filteredModules.size(); index++) {
            filteredModuleIndices.put(filteredModules.get(index), index);
        }
        for (CardWidgets widgets : cardWidgets.values()) {
            widgets.status.setMessage(UiTheme.text(statusText(widgets.module)));
            widgets.favorite.setTooltip(Tooltip.create(UiTheme.text(
                    (widgets.module.isFavorite() ? "Remove " : "Add ") + widgets.module.name()
                            + (widgets.module.isFavorite() ? " from" : " to") + " favorites")));
        }

        int contentWidth = this.width - contentLeft - 28;
        int columns = contentWidth >= 660 ? 3 : contentWidth >= 430 ? 2 : 1;
        int maxRows = Math.max(1, (this.height - CONTENT_TOP - CONTENT_BOTTOM + CARD_GAP)
                / (CARD_HEIGHT + CARD_GAP));
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        scrollRow = Math.max(0, Math.min(scrollRow, Math.max(0, totalRows - maxRows)));
        displayedScrollRow = Math.min(displayedScrollRow, scrollRow);
        updateCardWidgets(columns, maxRows);
    }

    private void updateCardWidgets(int columns, int maxRows) {
        int contentWidth = this.width - contentLeft - 28;
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int firstRow = (int) Math.floor(displayedScrollRow);
        int start = Math.min(filteredModules.size(), firstRow * columns);
        int end = Math.min(filteredModules.size(),
                (int) Math.ceil((displayedScrollRow + maxRows) * columns));
        for (CardWidgets widgets : cardWidgets.values()) {
            int index = filteredModuleIndices.getOrDefault(widgets.module, -1);
            boolean visible = index >= start && index < end;
            if (visible) {
                int column = index % columns;
                int row = index / columns;
                int left = contentLeft + column * (cardWidth + CARD_GAP);
                int cardTop = CONTENT_TOP
                        + (int) Math.round((row - displayedScrollRow) * (CARD_HEIGHT + CARD_GAP));
                visible = cardTop >= CONTENT_TOP
                        && cardTop + CARD_HEIGHT <= this.height - CONTENT_BOTTOM;
                widgets.gear.setPosition(left + cardWidth - 30, cardTop + 8);
                widgets.favorite.setPosition(left + UiTheme.SPACE_2, cardTop + 8);
                widgets.gear.setHeight(UiTheme.CONTROL_HEIGHT);
                widgets.favorite.setHeight(UiTheme.CONTROL_HEIGHT);
                widgets.status.setPosition(left + UiTheme.SPACE_2, cardTop + 80);
                widgets.status.setWidth(cardWidth - UiTheme.SPACE_2 * 2);
            }
            widgets.status.visible = visible;
            widgets.gear.visible = visible;
            widgets.favorite.visible = visible;
            widgets.status.active = visible && !widgets.module.isLocked();
            widgets.gear.active = visible && !widgets.module.isLocked();
        }
    }

    private void animateCardScroll() {
        long now = System.nanoTime();
        if (lastScrollFrameNanos == 0) {
            lastScrollFrameNanos = now;
        }
        double elapsedSeconds = Math.min(0.05, (now - lastScrollFrameNanos) / 1_000_000_000.0);
        lastScrollFrameNanos = now;
        double blend = 1.0 - Math.exp(-14.0 * elapsedSeconds);
        displayedScrollRow += (scrollRow - displayedScrollRow) * blend;
        if (Math.abs(scrollRow - displayedScrollRow) < 0.001) {
            displayedScrollRow = scrollRow;
        }
    }

    private boolean matchesFilter(Module module) {
        return switch (selectedFilter) {
            case "ALL" -> true;
            case "HUD" -> module.category() == ModuleCategory.HUD || module.category() == ModuleCategory.SERVER;
            case "NEW" -> module.isNew();
            case "COMBAT" -> module.category() == ModuleCategory.COMBAT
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
        return "HUD edit: " + (TansClient.preferences().hudEditMode().value() ? "On" : "Off");
    }

    private static String serverCompatibleModeLabel() {
        return "Server-compatible: "
                + (TansClient.preferences().serverCompatibleMode().value() ? "On" : "Off");
    }

    private static String themeColorText() {
        return String.format(Locale.ROOT, "Theme color: #%08X", TansClient.preferences().themeColor().value());
    }

    private static String menuScaleText(String direction) {
        return "Menu size " + direction;
    }

    private static String menuOpacityText(String direction) {
        return "Opacity " + direction;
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

    private int textLeftOffset(int cardLeft) {
        return cardLeft + 48;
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

    private static final class ModuleStatusButton extends Button implements ThemedButtonContent {
        private final Module module;

        private ModuleStatusButton(Module module, OnPress onPress) {
            super(0, 0, 78, 18, UiTheme.text(statusText(module)), onPress, DEFAULT_NARRATION);
            this.module = module;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean pressed = isHovered() && Minecraft.getInstance().mouseHandler.isLeftPressed();
            int fill = UiButtonRenderer.stateColor(
                    module.isEnabled() ? UiTheme.SUCCESS : UiTheme.CARD,
                    active,
                    isHoveredOrFocused(),
                    pressed
            );
            UiButtonRenderer.draw(graphics, getX(), getY(), width, height, fill, UiTheme.RADIUS_SMALL);
            graphics.drawCenteredString(
                    Minecraft.getInstance().font,
                    UiTheme.text(getMessage()),
                    getX() + width / 2,
                    getY() + (height - Minecraft.getInstance().font.lineHeight) / 2,
                    !active ? UiTheme.TEXT_MUTED : UiTheme.TEXT
            );
        }
    }

    private static final class ModuleIconButton extends Button implements ThemedButtonContent {
        private final Module module;
        private final boolean favorite;

        private ModuleIconButton(Module module, boolean favorite, OnPress onPress) {
            super(0, 0, 24, 22, UiTheme.text(
                    (favorite ? "Favorite " : "Open settings for ") + module.name()),
                    onPress, DEFAULT_NARRATION);
            this.module = module;
            this.favorite = favorite;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean pressed = isHovered() && Minecraft.getInstance().mouseHandler.isLeftPressed();
            int fill = UiButtonRenderer.stateColor(
                    UiTheme.CARD,
                    active,
                    isHoveredOrFocused(),
                    pressed
            );
            UiButtonRenderer.draw(graphics, getX(), getY(), width, height, fill, UiTheme.RADIUS_SMALL);
            if (favorite) {
                IconTexture.drawStar(graphics, getX() + width / 2, getY() + height / 2,
                        module.isFavorite());
            } else {
                IconTexture.drawGear(graphics, getX() + width / 2, getY() + height / 2, 12);
            }
        }
    }

    private record CardWidgets(Module module, Button status, Button gear, Button favorite) {}

    private record WaypointWidgets(Waypoint waypoint, Button rename, Button color, Button icon, Button delete) {}

    private record WidgetPosition(AbstractWidget widget, int baseY) {}
}
