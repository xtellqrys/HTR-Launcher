package com.tanlauncher.tansclient.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class HtrMultiplayerScreen extends JoinMultiplayerScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private final Set<String> favoriteAddresses = loadFavorites();
    private final List<ServerSelectionList.Entry> allEntries = new ArrayList<>();
    private List<ServerSelectionList.Entry> displayedEntries = List.of();
    private EditBox searchBox;
    private Button favoriteButton;
    private String searchText = "";
    private String statusMessage = "";
    private int panelLeft;
    private int panelWidth;
    private int listTop;

    public HtrMultiplayerScreen(Screen parent) {
        super(parent);
    }

    @Override
    protected void init() {
        super.init();
        panelWidth = Math.min(this.width - 24, 980);
        panelLeft = (this.width - panelWidth) / 2;
        listTop = 108;
        searchBox = new EditBox(this.font, panelLeft + 18, 74, panelWidth - 36, 20,
                UiTheme.text("Search servers"));
        searchBox.setHint(UiTheme.text("Search name, address, or MOTD"));
        searchBox.setValue(searchText);
        searchBox.setResponder(value -> {
            searchText = value;
            applyFilter();
        });
        addRenderableWidget(searchBox);
        favoriteButton = Button.builder(UiTheme.text("Pin selected"), button -> toggleFavorite())
                .bounds(0, 0, 100, 22)
                .build();
        favoriteButton.active = false;
        addRenderableWidget(favoriteButton);
        allEntries.clear();
        allEntries.addAll(serverSelectionList.children());
        buttons().forEach(button -> button.setMessage(UiTheme.text(button.getMessage())));
        applyFilter();
        positionListAndActions();
    }

    private void positionListAndActions() {
        List<Button> actionButtons = buttons();
        int columns = Math.min(3, Math.max(1, actionButtons.size()));
        int rows = (actionButtons.size() + columns - 1) / columns;
        int footerTop = this.height - 20 - rows * 28;
        serverSelectionList.updateSizeAndPosition(
                panelWidth - 36,
                Math.max(100, footerTop - listTop - 8),
                panelLeft + 18,
                listTop
        );
        int gap = 8;
        int buttonWidth = (panelWidth - 36 - (columns - 1) * gap) / columns;
        for (int index = 0; index < actionButtons.size(); index++) {
            Button button = actionButtons.get(index);
            button.setWidth(buttonWidth);
            button.setHeight(22);
            button.setPosition(
                    panelLeft + 18 + (index % columns) * (buttonWidth + gap),
                    footerTop + (index / columns) * 28
            );
        }
    }

    @Override
    public void tick() {
        super.tick();
        List<ServerSelectionList.Entry> nativeEntries = new ArrayList<>(serverSelectionList.children());
        if (!nativeEntries.equals(displayedEntries)) {
            allEntries.clear();
            allEntries.addAll(nativeEntries);
            applyFilter();
        }
    }

    @Override
    protected void onSelectedChange() {
        super.onSelectedChange();
        updateFavoriteButton();
    }

    private void applyFilter() {
        if (serverSelectionList == null) {
            return;
        }
        ServerSelectionList.Entry selected = serverSelectionList.getSelected();
        String query = searchText.trim().toLowerCase(Locale.ROOT);
        List<ServerSelectionList.Entry> visible = allEntries.stream()
                .filter(entry -> matches(entry, query))
                .sorted(Comparator.comparingInt(this::favoriteOrder))
                .toList();
        serverSelectionList.replaceEntries(visible);
        if (selected != null && visible.contains(selected)) {
            serverSelectionList.setSelected(selected);
        }
        displayedEntries = List.copyOf(visible);
        updateFavoriteButton();
    }

    private boolean matches(ServerSelectionList.Entry entry, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String searchable = entry.getNarration().getString();
        if (entry instanceof ServerSelectionList.OnlineServerEntry online) {
            searchable += " " + online.getServerData().ip + " "
                    + online.getServerData().name;
            if (online.getServerData().motd != null) {
                searchable += " " + online.getServerData().motd.getString();
            }
        }
        return searchable.toLowerCase(Locale.ROOT).contains(query);
    }

    private int favoriteOrder(ServerSelectionList.Entry entry) {
        return entry instanceof ServerSelectionList.OnlineServerEntry online
                && favoriteAddresses.contains(normalizeAddress(online.getServerData().ip)) ? 0 : 1;
    }

    private void toggleFavorite() {
        ServerSelectionList.Entry selected = serverSelectionList.getSelected();
        if (!(selected instanceof ServerSelectionList.OnlineServerEntry online)) {
            statusMessage = "Select one of your saved servers to pin it.";
            return;
        }
        String address = normalizeAddress(online.getServerData().ip);
        if (!favoriteAddresses.add(address)) {
            favoriteAddresses.remove(address);
            statusMessage = "Server unpinned.";
        } else {
            statusMessage = "Server pinned to the top.";
        }
        saveFavorites();
        applyFilter();
    }

    private void updateFavoriteButton() {
        if (favoriteButton == null || serverSelectionList == null) {
            return;
        }
        ServerSelectionList.Entry selected = serverSelectionList.getSelected();
        boolean selectedServer = selected instanceof ServerSelectionList.OnlineServerEntry;
        favoriteButton.active = selectedServer;
        if (selected instanceof ServerSelectionList.OnlineServerEntry online
                && favoriteAddresses.contains(normalizeAddress(online.getServerData().ip))) {
            favoriteButton.setMessage(UiTheme.text("Unpin selected"));
        } else {
            favoriteButton.setMessage(UiTheme.text("Pin selected"));
        }
    }

    private void saveFavorites() {
        Path path = favoritesPath();
        try {
            Files.createDirectories(path.getParent());
            JsonArray json = new JsonArray();
            favoriteAddresses.stream().sorted().forEach(json::add);
            Files.writeString(path, json.toString());
        } catch (IOException error) {
            statusMessage = "Could not save server favorites: " + error.getMessage();
            LOGGER.error("Could not save HTR multiplayer favorites.", error);
        }
    }

    private static Set<String> loadFavorites() {
        Path path = favoritesPath();
        if (!Files.isRegularFile(path)) {
            return new HashSet<>();
        }
        try {
            Set<String> addresses = new HashSet<>();
            for (JsonElement element : JsonParser.parseString(Files.readString(path)).getAsJsonArray()) {
                if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                    addresses.add(normalizeAddress(element.getAsString()));
                }
            }
            return addresses;
        } catch (IOException | IllegalStateException | com.google.gson.JsonParseException error) {
            LOGGER.error("Could not load HTR multiplayer favorites from {}.", path, error);
            return new HashSet<>();
        }
    }

    private static Path favoritesPath() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("tansclient").resolve("server-favorites.json");
    }

    private static String normalizeAddress(String address) {
        return address.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        CursorScrollModule module = CursorScrollModule.instance();
        double adjusted = module != null && module.isEnabled()
                ? verticalAmount * module.scrollMultiplier()
                : verticalAmount;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, adjusted);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                Math.min(this.width - 24, 980), this.height - 16,
                "MULTIPLAYER", "SERVER BROWSER");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (displayedEntries.isEmpty()) {
            String message = searchText.isBlank()
                    ? "No servers saved yet. Add one or use Direct Connection."
                    : "No servers match your search.";
            graphics.drawCenteredString(font, UiTheme.text(message), this.width / 2, listTop + 40,
                    UiTheme.TEXT_SECONDARY);
        }
        if (!statusMessage.isBlank()) {
            graphics.drawCenteredString(font, UiTheme.text(statusMessage), this.width / 2,
                    this.height - 12, UiTheme.TEXT_SECONDARY);
        }
    }

    private List<Button> buttons() {
        List<Button> buttons = new ArrayList<>();
        for (var child : children()) {
            if (child instanceof Button button) {
                buttons.add(button);
            }
        }
        return buttons;
    }
}
