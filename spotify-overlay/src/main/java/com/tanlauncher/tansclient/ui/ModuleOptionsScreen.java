package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.Setting;
import com.tanlauncher.tansclient.setting.StringListSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class ModuleOptionsScreen extends Screen {
    private static final int ROW_HEIGHT = 84;
    private static final int ROW_GAP = 12;

    private final Screen parent;
    private final Module module;
    private final Runnable save;
    private final List<SettingWidgets> settingWidgets = new ArrayList<>();
    private final List<SettingWidgets> visibleSettingWidgets = new ArrayList<>();
    private List<String> moduleDescriptionLines = List.of();
    private String errorMessage = "";
    private String searchQuery = "";
    private int scrollRows;
    private int panelLeft;
    private int panelWidth;
    private int columns;
    private int cardWidth;
    private int viewportTop;
    private int viewportBottom;
    private int visibleRows;
    private int sidebarWidth;
    private int searchTop;
    private int hudScaleTop;
    private int hudScaleTrackLeft;
    private int hudScaleTrackRight;
    private Button hudScaleDown;
    private Button hudScaleUp;
    private Button resetButton;
    private Button backButton;
    private EditBox searchBox;
    private NumberSetting draggingSliderSetting;
    private Button sidebarEditHud;
    private Button sidebarExport;
    private Button sidebarImport;
    private boolean draggingHudScale;

    public ModuleOptionsScreen(Screen parent, Module module, Runnable save) {
        super(UiTheme.text(module.name() + " options"));
        this.parent = parent;
        this.module = Objects.requireNonNull(module, "module");
        this.save = Objects.requireNonNull(save, "save");
    }

    @Override
    protected void init() {
        sidebarWidth = Math.max(this.width < 760 ? 140 : 200, (int) Math.round(this.width * 0.20));
        panelLeft = this.width >= 500 ? sidebarWidth + 20 : 12;
        panelWidth = Math.max(220, this.width - panelLeft - 20);
        moduleDescriptionLines = UiText.wrap(this.font, module.description(), panelWidth - 24, 2);
        columns = panelWidth >= 620 ? 2 : 1;
        cardWidth = (panelWidth - ROW_GAP * (columns - 1)) / columns;

        int tabGap = 4;
        int closeWidth = Math.min(76, Math.max(40, (this.width - panelLeft) / 4));
        int tabsEnd = this.width - closeWidth - 12;
        int tabsStart = panelLeft;
        int tabWidth = Math.min(92, Math.max(20,
                (tabsEnd - tabsStart - tabGap * 4) / ModuleMenuScreen.Tab.values().length));
        int tabsLeft = tabsStart;
        for (int index = 0; index < ModuleMenuScreen.Tab.values().length; index++) {
            ModuleMenuScreen.Tab tab = ModuleMenuScreen.Tab.values()[index];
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
            } : tab.title();
            addRenderableWidget(Button.builder(UiTheme.text(label),
                            button -> navigateToTab(tab))
                    .bounds(tabsLeft + index * (tabWidth + tabGap), 18, tabWidth, UiTheme.CONTROL_HEIGHT)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(UiTheme.text(tab.title())))
                    .build());
        }
        addRenderableWidget(Button.builder(UiTheme.text("Close"), button -> onClose())
                .bounds(this.width - closeWidth - 12, 18, closeWidth, UiTheme.CONTROL_HEIGHT)
                .build());

        backButton = new BackButton(button -> onClose());
        backButton.setPosition(panelLeft, 62);
        addRenderableWidget(backButton);
        searchTop = 84 + moduleDescriptionLines.size() * (this.font.lineHeight + UiTheme.SPACE_1)
                + UiTheme.SPACE_2;
        searchBox = new EditBox(this.font, panelLeft + 12, searchTop,
                Math.max(1, panelWidth - 24), 20,
                UiTheme.text("Search settings"));
        searchBox.setHint(UiTheme.text("Search settings"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(value -> {
            searchQuery = value;
            scrollRows = 0;
            rebuildFilteredSettings();
            updateSettingLayout();
        });
        addRenderableWidget(searchBox);
        sidebarEditHud = Button.builder(UiTheme.text("Edit HUD layout"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, TansClient.modules(), TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(12, this.height - 48, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        sidebarExport = Button.builder(UiTheme.text("Export config"), button -> {
                    try {
                        errorMessage = "Exported " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        errorMessage = "Could not export config: " + error.getMessage();
                    }
                })
                .bounds(12, this.height - 104, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        sidebarImport = Button.builder(UiTheme.text("Import config"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        errorMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        errorMessage = "Could not import config: " + error.getMessage();
                    }
                })
                .bounds(12, this.height - 76, sidebarWidth, UiTheme.CONTROL_HEIGHT)
                .build();
        addRenderableWidget(sidebarEditHud);
        addRenderableWidget(sidebarExport);
        addRenderableWidget(sidebarImport);

        if (module instanceof HudModule) {
            hudScaleTop = searchTop + 20 + UiTheme.SPACE_2;
            hudScaleTrackLeft = panelLeft + 100;
            hudScaleTrackRight = Math.max(hudScaleTrackLeft + 24, panelLeft + panelWidth - 132);
            hudScaleDown = Button.builder(UiTheme.text("-"), button -> adjustHudScale(-0.05f))
                    .bounds(panelLeft + panelWidth - 60, hudScaleTop, 24, 20)
                    .build();
            hudScaleUp = Button.builder(UiTheme.text("+"), button -> adjustHudScale(0.05f))
                    .bounds(panelLeft + panelWidth - 30, hudScaleTop, 24, 20)
                    .build();
            addRenderableWidget(hudScaleDown);
            addRenderableWidget(hudScaleUp);
            viewportTop = hudScaleTop + 20 + UiTheme.SPACE_3;
        } else {
            viewportTop = searchTop + 20 + UiTheme.SPACE_3;
        }
        viewportBottom = this.height - 54;
        visibleRows = Math.max(1, (viewportBottom - viewportTop + ROW_GAP) / (ROW_HEIGHT + ROW_GAP));

        for (Setting<?> setting : module.settings()) {
            settingWidgets.add(createSettingWidgets(setting));
        }

        resetButton = Button.builder(UiTheme.text("Reset to defaults"), button -> {
                    module.resetSettings();
                    if (module instanceof HudModule hudModule) {
                        hudModule.setScale(1.0f);
                    }
                    errorMessage = "";
                    updateControlLabels();
                    save.run();
                })
                .bounds(panelLeft, this.height - 32, 138, 20)
                .build();
        addRenderableWidget(resetButton);
        addRenderableWidget(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(panelLeft + panelWidth - 80, this.height - 32, 80, 20)
                .build());

        rebuildFilteredSettings();
        updateSettingLayout();
        updateControlLabels();
    }

    private SettingWidgets createSettingWidgets(Setting<?> setting) {
        List<AbstractWidget> widgets = new ArrayList<>();
        if (setting instanceof BooleanSetting booleanSetting) {
            Button toggle = Button.builder(Component.empty(), button -> {
                        booleanSetting.setValue(!booleanSetting.value());
                        updateControlLabels();
                        save.run();
                    })
                    .bounds(0, 0, 110, 20)
                    .build();
            widgets.add(toggle);
            addRenderableWidget(toggle);
        } else if (setting instanceof NumberSetting numberSetting) {
            Button decrease = Button.builder(UiTheme.text("−"), button -> {
                        numberSetting.setValue(Math.max(
                                numberSetting.minimum(),
                                numberSetting.value() - numberSetting.step()
                        ));
                        save.run();
                    })
                    .bounds(0, 0, 28, 20)
                    .build();
            Button increase = Button.builder(UiTheme.text("+"), button -> {
                        numberSetting.setValue(Math.min(
                                numberSetting.maximum(),
                                numberSetting.value() + numberSetting.step()
                        ));
                        save.run();
                    })
                    .bounds(0, 0, 28, 20)
                    .build();
            widgets.add(decrease);
            widgets.add(increase);
            addRenderableWidget(decrease);
            addRenderableWidget(increase);
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            Button option = Button.builder(Component.empty(), button -> {
                        nextEnumValue(enumSetting);
                        updateControlLabels();
                        save.run();
                    })
                    .bounds(0, 0, 110, 20)
                    .build();
            widgets.add(option);
            addRenderableWidget(option);
        } else if (setting instanceof ColorSetting colorSetting) {
            Button color = Button.builder(Component.empty(), button -> {
                        Minecraft.getInstance().setScreen(new ColorPickerScreen(this, colorSetting, () -> {
                            updateControlLabels();
                            save.run();
                        }));
                    })
                    .bounds(0, 0, 110, 20)
                    .build();
            widgets.add(color);
            addRenderableWidget(color);
        } else if (setting instanceof StringSetting stringSetting) {
            EditBox editBox = new EditBox(this.font, 0, 0, Math.max(72, cardWidth - 104), 20,
                    UiTheme.text(stringSetting.label()));
            editBox.setMaxLength(stringSetting.maximumLength());
            editBox.setValue(stringSetting.value());
            Button apply = Button.builder(UiTheme.text("Apply"), button -> {
                        try {
                            stringSetting.setValue(editBox.getValue());
                            errorMessage = "";
                            save.run();
                        } catch (IllegalArgumentException error) {
                            errorMessage = error.getMessage();
                        }
                    })
                    .bounds(0, 0, 60, 20)
                    .build();
            widgets.add(editBox);
            widgets.add(apply);
            addRenderableWidget(editBox);
            addRenderableWidget(apply);
        } else if (setting instanceof StringListSetting listSetting) {
            EditBox editBox = new EditBox(this.font, 0, 0, Math.max(72, cardWidth - 104), 20,
                    UiTheme.text(listSetting.label()));
            editBox.setMaxLength(512);
            editBox.setValue(String.join(", ", listSetting.value()));
            Button apply = Button.builder(UiTheme.text("Apply"), button -> {
                        try {
                            listSetting.setValue(parseList(editBox.getValue()));
                            errorMessage = "";
                            save.run();
                        } catch (IllegalArgumentException error) {
                            errorMessage = error.getMessage();
                        }
                    })
                    .bounds(0, 0, 60, 20)
                    .build();
            widgets.add(editBox);
            widgets.add(apply);
            addRenderableWidget(editBox);
            addRenderableWidget(apply);
        }
        if (!widgets.isEmpty()) {
            Button reset = Button.builder(UiTheme.text("Reset"), button -> resetSetting(setting, widgets))
                    .bounds(0, 0, 48, 20)
                    .build();
            widgets.add(reset);
            addRenderableWidget(reset);
        }
        return new SettingWidgets(setting, widgets,
                UiText.wrap(this.font, setting.description(), Math.max(1, cardWidth - 20), 2));
    }

    private void updateSettingLayout() {
        int totalRows = (visibleSettingWidgets.size() + columns - 1) / columns;
        int maximumScroll = Math.max(0, totalRows - visibleRows);
        scrollRows = Math.max(0, Math.min(scrollRows, maximumScroll));
        int firstIndex = scrollRows * columns;
        int lastIndex = Math.min(visibleSettingWidgets.size(), (scrollRows + visibleRows) * columns);

        for (int index = 0; index < settingWidgets.size(); index++) {
            SettingWidgets row = settingWidgets.get(index);
            int visibleIndex = visibleSettingWidgets.indexOf(row);
            boolean visible = visibleIndex >= firstIndex && visibleIndex < lastIndex;
            for (AbstractWidget widget : row.widgets()) {
                widget.visible = visible;
            }
            if (!visible || row.widgets().isEmpty()) {
                continue;
            }

            int rowIndex = visibleIndex - firstIndex;
            int column = rowIndex % columns;
            int line = rowIndex / columns;
            int left = panelLeft + column * (cardWidth + ROW_GAP);
            int top = viewportTop + line * (ROW_HEIGHT + ROW_GAP);
            positionControl(row, left, top);
        }
    }

    private void rebuildFilteredSettings() {
        visibleSettingWidgets.clear();
        String query = searchQuery.toLowerCase(Locale.ROOT).trim();
        for (SettingWidgets row : settingWidgets) {
            if (query.isEmpty()
                    || row.setting().label().toLowerCase(Locale.ROOT).contains(query)
                    || row.setting().description().toLowerCase(Locale.ROOT).contains(query)) {
                visibleSettingWidgets.add(row);
            }
        }
    }

    private void positionControl(SettingWidgets row, int left, int top) {
        List<AbstractWidget> widgets = row.widgets();
        int y = top + 48;
        int right = left + cardWidth - 10;
        if (widgets.size() > 1) {
            widgets.get(widgets.size() - 1).setPosition(right - 48, y);
        }
        if (row.setting() instanceof BooleanSetting || row.setting() instanceof EnumSetting<?>
                || row.setting() instanceof ColorSetting) {
            widgets.get(0).setWidth(row.setting() instanceof BooleanSetting ? 68 : 76);
            widgets.get(0).setPosition(right - (row.setting() instanceof BooleanSetting ? 122 : 130), y);
        } else if (row.setting() instanceof NumberSetting) {
            widgets.get(0).setPosition(right - 112, y);
            widgets.get(1).setPosition(right - 80, y);
        } else if (row.setting() instanceof StringSetting || row.setting() instanceof StringListSetting) {
            AbstractWidget apply = widgets.get(1);
            apply.setWidth(50);
            apply.setPosition(right - 104, y);
            widgets.get(0).setPosition(left + 10, y);
            widgets.get(0).setWidth(Math.max(48, cardWidth - 158));
        }
    }

    private void resetSetting(Setting<?> setting, List<AbstractWidget> widgets) {
        setting.reset();
        if (setting instanceof StringSetting stringSetting && widgets.get(0) instanceof EditBox editBox) {
            editBox.setValue(stringSetting.value());
        } else if (setting instanceof StringListSetting listSetting
                && widgets.get(0) instanceof EditBox editBox) {
            editBox.setValue(String.join(", ", listSetting.value()));
        }
        errorMessage = "";
        updateControlLabels();
        save.run();
    }

    private void updateControlLabels() {
        for (SettingWidgets row : settingWidgets) {
            if (row.setting() instanceof BooleanSetting booleanSetting) {
                ((Button) row.widgets().get(0)).setMessage(UiTheme.text(booleanSetting.value() ? "ON" : "OFF"));
            } else if (row.setting() instanceof EnumSetting<?> enumSetting) {
                ((Button) row.widgets().get(0)).setMessage(UiTheme.text(formatEnumValue(enumSetting.value().name())));
            } else if (row.setting() instanceof ColorSetting colorSetting) {
                ((Button) row.widgets().get(0)).setMessage(UiTheme.text(
                        String.format(Locale.ROOT, "#%08X", colorSetting.value())));
            }
        }
    }

    private void adjustHudScale(float amount) {
        if (module instanceof HudModule hudModule) {
            hudModule.setScale(Math.max(0.5f, Math.min(2.0f, hudModule.scale() + amount)));
            save.run();
        }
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
        UiShape.rounded(graphics, 8, 58, 12 + sidebarWidth, this.height - 10,
                MenuScale.withAlpha(UiTheme.SIDEBAR, opacity), 6);
        graphics.fill(12 + sidebarWidth, 58, 13 + sidebarWidth, this.height - 10, UiTheme.BORDER);
        UiText.drawTracked(graphics, this.font, "HTR CLIENT", 20, 24, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text("MODULE LIBRARY"), 20, 39, UiTheme.TEXT_MUTED, false);
        graphics.fill(20, 72, 48, 100, UiTheme.CARD_HOVER);
        IconTexture.drawModule(graphics, module.id(), 34, 86, 18);
        UiText.drawTracked(graphics, this.font, "DEFAULT PROFILE", 58, 76, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text(module.category().name()), 58, 90, UiTheme.TEXT_MUTED, false);
        graphics.fill(20, 112, 12 + sidebarWidth - 12, 113, UiTheme.BORDER);

        UiShape.rounded(graphics, panelLeft, 58, panelLeft + panelWidth, this.height - 46,
                MenuScale.withAlpha(UiTheme.CARD, opacity + 0.15), 6);
        graphics.fill(panelLeft, 58, panelLeft + panelWidth, 60, TansClient.preferences().themeColor().value());
        IconTexture.drawBack(graphics, panelLeft + 12, 73, 12);
        UiText.drawTracked(graphics, this.font,
                UiText.clamp(this.font, module.name().toUpperCase(Locale.ROOT), Math.max(1, panelWidth - 180)),
                panelLeft + 34, 66, UiTheme.TEXT, 1);
        for (int line = 0; line < moduleDescriptionLines.size(); line++) {
            graphics.drawString(this.font, UiTheme.text(moduleDescriptionLines.get(line)),
                    panelLeft + 34, 84 + line * (this.font.lineHeight + UiTheme.SPACE_1),
                    UiTheme.TEXT_SECONDARY, false);
        }

        if (module instanceof HudModule hudModule) {
            graphics.drawString(this.font, UiTheme.text("Scale"), panelLeft + 12,
                    hudScaleTop + 6, UiTheme.TEXT, false);
            graphics.drawString(this.font, UiTheme.text(String.format(Locale.ROOT, "%.2f", hudModule.scale())),
                    hudScaleTrackRight + 6, hudScaleTop + 6, UiTheme.TEXT, false);
            int scaleLeft = hudScaleTrackLeft;
            int scaleRight = hudScaleTrackRight;
            int scaleY = hudScaleTop + 9;
            double scaleProgress = (hudModule.scale() - 0.5) / 1.5;
            int scaleFilledTo = scaleLeft + (int) ((scaleRight - scaleLeft) * scaleProgress);
            graphics.fill(scaleLeft, scaleY, scaleRight, scaleY + 3, UiTheme.BORDER);
            graphics.fill(scaleLeft, scaleY, scaleFilledTo, scaleY + 3, UiTheme.ACCENT);
            graphics.fill(scaleFilledTo - 3, scaleY - 3, scaleFilledTo + 3, scaleY + 6, UiTheme.TEXT);
        }

        for (int index = scrollRows * columns;
             index < Math.min(visibleSettingWidgets.size(), (scrollRows + visibleRows) * columns);
             index++) {
            SettingWidgets row = visibleSettingWidgets.get(index);
            if (row.widgets().isEmpty() || !row.widgets().get(0).visible) {
                continue;
            }
            int visibleIndex = index - scrollRows * columns;
            int column = visibleIndex % columns;
            int line = visibleIndex / columns;
            int left = panelLeft + column * (cardWidth + ROW_GAP);
            int top = viewportTop + line * (ROW_HEIGHT + ROW_GAP);
            UiShape.rounded(graphics, left, top, left + cardWidth, top + ROW_HEIGHT, UiTheme.CARD, 5);
            graphics.fill(left, top, left + cardWidth, top + 1, UiTheme.BORDER);
            graphics.drawString(this.font, UiTheme.text(row.setting().label()), left + 10, top + 8, UiTheme.TEXT, false);
            if (!row.descriptionLines().isEmpty()) {
                for (int descriptionLine = 0; descriptionLine < row.descriptionLines().size(); descriptionLine++) {
                    graphics.drawString(this.font, UiTheme.text(row.descriptionLines().get(descriptionLine)), left + 10,
                            top + 25 + descriptionLine * 10, UiTheme.TEXT_MUTED, false);
                }
            }
            if (row.setting() instanceof NumberSetting numberSetting) {
                int trackLeft = left + 10;
                int trackRight = numberTrackRight(left);
                int trackY = top + 61;
                double progress = (numberSetting.value() - numberSetting.minimum())
                        / (numberSetting.maximum() - numberSetting.minimum());
                int filledTo = trackLeft + (int) ((trackRight - trackLeft) * progress);
                graphics.fill(trackLeft, trackY, trackRight, trackY + 3, UiTheme.BORDER);
                graphics.fill(trackLeft, trackY, filledTo, trackY + 3, UiTheme.ACCENT);
                graphics.fill(filledTo - 3, trackY - 3, filledTo + 3, trackY + 6, UiTheme.TEXT);
                graphics.drawString(this.font, UiTheme.text(String.format(Locale.ROOT, "%.2f", numberSetting.value())),
                        left + cardWidth - 170, top + 53, UiTheme.TEXT_SECONDARY, false);
            } else if (row.setting() instanceof ColorSetting colorSetting) {
                graphics.fill(left + 10, top + 51, left + 24, top + 65, colorSetting.value());
            }
        }

        int totalRows = (visibleSettingWidgets.size() + columns - 1) / columns;
        if (totalRows > visibleRows) {
            int trackX = panelLeft + panelWidth - 4;
            int trackTop = viewportTop;
            int trackHeight = viewportBottom - viewportTop;
            int thumbHeight = Math.max(24, trackHeight * visibleRows / totalRows);
            int maximum = totalRows - visibleRows;
            int thumbTop = trackTop + (trackHeight - thumbHeight) * scrollRows / maximum;
            graphics.fill(trackX, trackTop, trackX + 2, trackTop + trackHeight, UiTheme.BORDER);
            graphics.fill(trackX - 1, thumbTop, trackX + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
        }
        if (visibleSettingWidgets.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text("No settings match this search."),
                    panelLeft + panelWidth / 2, viewportTop + 18, UiTheme.TEXT_SECONDARY);
        }
        if (!errorMessage.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(trim(errorMessage, 70)), panelLeft + 150,
                    this.height - 28, 0xFFFF7777);
        }

        super.render(
                graphics,
                mappedMouseX,
                mappedMouseY,
                delta
        );
        MenuScale.pop(graphics);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double mappedX = MenuScale.mapX(mouseX, this.width);
        double mappedY = MenuScale.mapY(mouseY, this.height);
        if (mappedX >= panelLeft && mappedX <= panelLeft + panelWidth
                && mappedY >= viewportTop && mappedY < viewportBottom) {
            int totalRows = (visibleSettingWidgets.size() + columns - 1) / columns;
            int maximum = Math.max(0, totalRows - visibleRows);
            int steps = CursorScrollModule.instance() != null
                    && CursorScrollModule.instance().isEnabled()
                    ? CursorScrollModule.instance().scrollSteps(verticalAmount)
                    : 1;
            scrollRows = Math.max(0, Math.min(maximum, scrollRows + (verticalAmount < 0 ? steps : -steps)));
            updateSettingLayout();
            return true;
        }
        return super.mouseScrolled(mappedX, mappedY, horizontalAmount, verticalAmount);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(MenuScale.mapX(mouseX, this.width), MenuScale.mapY(mouseY, this.height));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (module instanceof HudModule && mapped.y() >= hudScaleTop + 3 && mapped.y() <= hudScaleTop + 18
                && mapped.x() >= hudScaleTrackLeft && mapped.x() <= hudScaleTrackRight) {
            draggingHudScale = true;
            updateHudScaleFromMouse(mapped.x());
            return true;
        }
        int totalRows = (visibleSettingWidgets.size() + columns - 1) / columns;
        if (totalRows > visibleRows && mapped.x() >= panelLeft + panelWidth - 10
                && mapped.y() >= viewportTop && mapped.y() < viewportBottom) {
            updateScrollFromY(mapped.y());
            return true;
        }
        NumberSetting slider = numberSliderAt(mapped.x(), mapped.y());
        if (slider != null) {
            draggingSliderSetting = slider;
            updateNumberSlider(slider, mapped.x());
            return true;
        }
        return super.mouseClicked(mapped, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingHudScale = false;
        draggingSliderSetting = null;
        return super.mouseReleased(MenuScale.map(event, this.width, this.height));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (draggingHudScale) {
            updateHudScaleFromMouse(mapped.x());
            return true;
        }
        if (draggingSliderSetting != null) {
            updateNumberSlider(draggingSliderSetting, mapped.x());
            return true;
        }
        return super.mouseDragged(
                mapped,
                dragX / MenuScale.valueX(),
                dragY / MenuScale.valueY()
        );
    }

    private NumberSetting numberSliderAt(double x, double y) {
        int first = scrollRows * columns;
        int end = Math.min(visibleSettingWidgets.size(), (scrollRows + visibleRows) * columns);
        for (int index = first; index < end; index++) {
            SettingWidgets row = visibleSettingWidgets.get(index);
            if (!(row.setting() instanceof NumberSetting numberSetting)) {
                continue;
            }
            int visibleIndex = index - first;
            int column = visibleIndex % columns;
            int line = visibleIndex / columns;
            int left = panelLeft + column * (cardWidth + ROW_GAP);
            int top = viewportTop + line * (ROW_HEIGHT + ROW_GAP);
            if (x >= left + 10 && x <= numberTrackRight(left)
                    && y >= top + 55 && y <= top + 70) {
                return numberSetting;
            }
        }
        return null;
    }

    private void updateNumberSlider(NumberSetting setting, double x) {
        int column = 0;
        for (int index = scrollRows * columns;
             index < Math.min(visibleSettingWidgets.size(), (scrollRows + visibleRows) * columns);
             index++) {
            if (visibleSettingWidgets.get(index).setting() == setting) {
                column = (index - scrollRows * columns) % columns;
                break;
            }
        }
        int left = panelLeft + column * (cardWidth + ROW_GAP);
        double progress = (x - (left + 10)) / Math.max(1, numberTrackRight(left) - (left + 10));
        progress = Math.max(0.0, Math.min(1.0, progress));
        setting.setValue(setting.minimum() + (setting.maximum() - setting.minimum()) * progress);
        save.run();
    }

    private void updateScrollFromY(double y) {
        int totalRows = (visibleSettingWidgets.size() + columns - 1) / columns;
        int maximum = Math.max(0, totalRows - visibleRows);
        double progress = (y - viewportTop) / Math.max(1, viewportBottom - viewportTop);
        scrollRows = Math.max(0, Math.min(maximum, (int) Math.round(progress * maximum)));
        updateSettingLayout();
    }

    private void updateHudScaleFromMouse(double x) {
        if (module instanceof HudModule hudModule) {
            double progress = (x - hudScaleTrackLeft) / Math.max(1, hudScaleTrackRight - hudScaleTrackLeft);
            hudModule.setScale((float) (0.5 + Math.max(0.0, Math.min(1.0, progress)) * 1.5));
            save.run();
        }
    }

    private int numberTrackRight(int left) {
        return Math.max(left + 24, left + cardWidth - 180);
    }

    @Override
    public void onClose() {
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    private void navigateToTab(ModuleMenuScreen.Tab tab) {
        if (parent instanceof ModuleMenuScreen menu) {
            menu.showTab(tab);
        } else {
            onClose();
        }
    }

    private static <E extends Enum<E>> void nextEnumValue(EnumSetting<E> setting) {
        List<E> values = setting.options();
        int index = values.indexOf(setting.value());
        setting.setValue(values.get((index + 1) % values.size()));
    }

    private static String formatEnumValue(String value) {
        String normalized = value.replace('_', ' ').toLowerCase(Locale.ROOT);
        return normalized.isEmpty()
                ? normalized
                : Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
    }

    private static List<String> parseList(String text) {
        List<String> values = new ArrayList<>();
        for (String item : text.split(",")) {
            String value = item.trim();
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return values;
    }

    private String trimToWidth(String value, int maximumWidth) {
        if (this.font.width(value) <= maximumWidth) {
            return value;
        }
        String shortened = value;
        while (!shortened.isEmpty() && this.font.width(shortened + "...") > maximumWidth) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 1) + "...";
    }

    private record SettingWidgets(Setting<?> setting, List<AbstractWidget> widgets, List<String> descriptionLines) {}

    private static final class BackButton extends Button {
        private BackButton(OnPress onPress) {
            super(0, 0, 24, 22, UiTheme.text("Back to module list"), onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UiButtonRenderer.draw(graphics, getX(), getY(), width, height,
                    UiButtonRenderer.stateColor(UiTheme.CARD, active, isHoveredOrFocused(), false), height / 2);
            IconTexture.drawBack(graphics, getX() + width / 2, getY() + height / 2, 12);
        }
    }
}
