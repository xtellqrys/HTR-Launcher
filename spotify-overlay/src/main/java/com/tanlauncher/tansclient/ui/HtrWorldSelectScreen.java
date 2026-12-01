package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.mixin.SelectWorldScreenAccessor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HtrWorldSelectScreen extends SelectWorldScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static SortMode sortMode = SortMode.LAST_PLAYED;
    private Button sortButton;

    public HtrWorldSelectScreen(Screen parent) {
        super(parent);
    }

    @Override
    protected void init() {
        super.init();
        int panelWidth = Math.min(this.width - 24, 980);
        int panelLeft = (this.width - panelWidth) / 2;
        boolean compact = panelWidth < 560;
        int listTop = compact ? 132 : 108;
        if (searchBox != null) {
            searchBox.setPosition(panelLeft + 18, 74);
            searchBox.setWidth(compact ? panelWidth - 36 : panelWidth - 272);
        }
        sortButton = Button.builder(sortLabel(), button -> {
                    sortMode = sortMode.next();
                    button.setMessage(sortLabel());
                    ((SelectWorldScreenAccessor) (Object) this)
                            .htr$getWorldSelectionList().reloadWorldList();
                })
                .bounds(compact ? panelLeft + 18 : panelLeft + panelWidth - 246,
                        compact ? 98 : 74,
                        compact ? panelWidth - 36 : 228,
                        20)
                .build();
        addRenderableWidget(sortButton);

        List<Button> buttons = buttons();
        buttons.forEach(button -> button.setMessage(UiTheme.text(button.getMessage())));
        int columns = Math.min(3, Math.max(1, buttons.size()));
        int rows = (buttons.size() + columns - 1) / columns;
        int footerTop = this.height - 20 - rows * 28;
        int listBottom = footerTop - 8;
        WorldSelectionList list = ((SelectWorldScreenAccessor) (Object) this).htr$getWorldSelectionList();
        list.updateSizeAndPosition(
                panelWidth - 36,
                Math.max(100, listBottom - listTop),
                panelLeft + 18,
                listTop
        );

        int gap = 8;
        int buttonWidth = (panelWidth - 36 - (columns - 1) * gap) / columns;
        for (int index = 0; index < buttons.size(); index++) {
            Button button = buttons.get(index);
            button.setWidth(buttonWidth);
            button.setHeight(22);
            button.setPosition(
                    panelLeft + 18 + (index % columns) * (buttonWidth + gap),
                    footerTop + (index / columns) * 28
            );
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                Math.min(this.width - 24, 980), this.height - 16,
                "WORLDS", "SINGLEPLAYER SAVES");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        WorldSelectionList list = ((SelectWorldScreenAccessor) (Object) this)
                .htr$getWorldSelectionList();
        if (list != null && list.children().isEmpty()) {
            String message = searchBox != null && !searchBox.getValue().isBlank()
                    ? "No worlds match your search."
                    : "No worlds yet. Create one to begin.";
            graphics.drawCenteredString(font, UiTheme.text(message), width / 2,
                    listTopForEmptyState(), UiTheme.TEXT_SECONDARY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        CursorScrollModule module = CursorScrollModule.instance();
        double adjusted = module != null && module.isEnabled()
                ? verticalAmount * module.scrollMultiplier()
                : verticalAmount;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, adjusted);
    }

    public static List<LevelSummary> sortSummaries(List<LevelSummary> summaries) {
        List<LevelSummary> sorted = new ArrayList<>(summaries);
        Map<String, Long> creationTimes = new HashMap<>();
        Comparator<LevelSummary> comparator = switch (sortMode) {
            case LAST_PLAYED -> Comparator.comparingLong(LevelSummary::getLastPlayed).reversed();
            case NAME -> Comparator.comparing(LevelSummary::getLevelName, String.CASE_INSENSITIVE_ORDER);
            case CREATED -> Comparator.comparingLong((LevelSummary summary) ->
                    creationTimes.computeIfAbsent(summary.getLevelId(), ignored -> createdAt(summary))).reversed();
        };
        sorted.sort(comparator.thenComparing(LevelSummary::getLevelId));
        return sorted;
    }

    private static long createdAt(LevelSummary summary) {
        Path worldPath = Minecraft.getInstance().getLevelSource()
                .getBaseDir().resolve(summary.getLevelId());
        try {
            return Files.readAttributes(worldPath, java.nio.file.attribute.BasicFileAttributes.class)
                    .creationTime().toMillis();
        } catch (IOException error) {
            LOGGER.warn("Could not read creation time for world '{}'; placing it last.", summary.getLevelId(), error);
            return Long.MIN_VALUE;
        }
    }

    private Component sortLabel() {
        return UiTheme.text("Sort: " + sortMode.label);
    }

    private int listTopForEmptyState() {
        return this.height / 2;
    }

    private List<Button> buttons() {
        List<Button> buttons = new ArrayList<>();
        for (var child : children()) {
            if (child instanceof Button button && button != sortButton) {
                buttons.add(button);
            }
        }
        return buttons;
    }

    private enum SortMode {
        LAST_PLAYED("Last played"),
        NAME("Name"),
        CREATED("Created");

        private final String label;

        SortMode(String label) {
            this.label = label;
        }

        private SortMode next() {
            SortMode[] modes = values();
            return modes[(ordinal() + 1) % modes.length];
        }
    }
}
