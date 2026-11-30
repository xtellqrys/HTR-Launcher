package com.tanlauncher.spotify;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class SpotifyScreen extends Screen {
    private static final long PLAYBACK_REFRESH_INTERVAL_MS = 2000;
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    private final int port;
    private final String token;
    private final List<SpotifyTrack> results = new ArrayList<>();
    private EditBox searchBox;
    private SpotifyPlayback playback;
    private String status = "Loading Spotify...";
    private long nextRefreshAt;
    private boolean actionPending;
    private boolean playbackPending;

    public SpotifyScreen() {
        super(Component.literal("Spotify"));
        this.port = parsePort(System.getProperty("tanslauncher.spotify.port"));
        this.token = System.getProperty("tanslauncher.spotify.token", "");
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int panelTop = this.height / 2 - 115;

        this.searchBox = new EditBox(this.font, centerX - 142, panelTop + 43, 232, 20, Component.literal("Search Spotify"));
        this.searchBox.setHint(Component.literal("Song or artist"));
        this.addRenderableWidget(this.searchBox);
        this.addRenderableWidget(Button.builder(Component.literal("Search"), button -> search())
                .bounds(centerX + 96, panelTop + 43, 48, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.literal("Previous"), button -> command("previous"))
                .bounds(centerX - 142, panelTop + 73, 70, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.literal("Play / Pause"), button -> command("toggle"))
                .bounds(centerX - 67, panelTop + 73, 100, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.literal("Next"), button -> command("next"))
                .bounds(centerX + 38, panelTop + 73, 58, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(centerX + 101, panelTop + 73, 43, 20)
                .build());
        refreshPlayback();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int panelWidth = 320;
        int panelHeight = 230;
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0x9910141D);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xDD1DB954);
        graphics.drawCenteredString(this.font, Component.literal("Spotify"), this.width / 2, top + 12, 0xFFFFFFFF);

        String currentTrack = playback != null && playback.track != null
                ? playback.track.name + " — " + String.join(", ", playback.track.artists)
                : "Nothing is playing";
        graphics.drawCenteredString(this.font, Component.literal(trim(currentTrack, 42)), this.width / 2, top + 29, 0xFFDDDDDD);
        graphics.drawCenteredString(this.font, Component.literal(trim(status, 48)), this.width / 2, top + 100, 0xFFAAAAAA);

        int listTop = top + 126;
        for (int index = 0; index < Math.min(results.size(), 4); index++) {
            SpotifyTrack track = results.get(index);
            int rowTop = listTop + index * 21;
            boolean hovered = mouseX >= left + 10 && mouseX <= left + panelWidth - 10
                    && mouseY >= rowTop - 2 && mouseY < rowTop + 19;
            if (hovered) {
                graphics.fill(left + 8, rowTop - 2, left + panelWidth - 8, rowTop + 19, 0x5533AA66);
            }
            graphics.drawString(this.font, Component.literal(trim(track.name, 32)), left + 14, rowTop + 1, 0xFFFFFFFF);
            graphics.drawString(this.font, Component.literal(trim(String.join(", ", track.artists), 40)), left + 14, rowTop + 11, 0xFFAAAAAA);
        }

        super.render(graphics, mouseX, mouseY, delta);
        if (!actionPending && !playbackPending && System.currentTimeMillis() >= nextRefreshAt) {
            refreshPlayback();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0 || results.isEmpty()) {
            return false;
        }
        int top = this.height / 2 - 115;
        int left = (this.width - 320) / 2;
        int listTop = top + 126;
        for (int index = 0; index < Math.min(results.size(), 4); index++) {
            int rowTop = listTop + index * 21;
            if (event.x() >= left + 8 && event.x() <= left + 312
                    && event.y() >= rowTop - 2 && event.y() < rowTop + 19) {
                play(results.get(index));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER && this.searchBox != null && this.searchBox.isFocused()) {
            search();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(null);
    }

    private void search() {
        if (this.actionPending) {
            return;
        }
        String query = this.searchBox.getValue().trim();
        if (query.isEmpty()) {
            this.status = "Enter a song or artist to search.";
            return;
        }
        this.actionPending = true;
        this.status = "Searching...";
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        request("GET", "/search?q=" + encoded, null)
                .thenAccept(body -> Minecraft.getInstance().execute(() -> {
                    this.actionPending = false;
                    SpotifyTrack[] tracks = GSON.fromJson(body, SpotifyTrack[].class);
                    this.results.clear();
                    this.results.addAll(Arrays.asList(tracks));
                    this.status = tracks.length == 0 ? "No tracks found." : "Select a track to play.";
                }))
                .exceptionally(error -> setError(error, true));
    }

    private void refreshPlayback() {
        if (this.actionPending || this.playbackPending) {
            return;
        }
        this.playbackPending = true;
        this.nextRefreshAt = System.currentTimeMillis() + PLAYBACK_REFRESH_INTERVAL_MS;
        request("GET", "/state", null)
                .thenAccept(body -> Minecraft.getInstance().execute(() -> {
                    this.playbackPending = false;
                    this.playback = body.equals("null") ? null : GSON.fromJson(body, SpotifyPlayback.class);
                    if (!this.actionPending) {
                        this.status = this.playback != null && this.playback.deviceName != null
                                ? "Device: " + this.playback.deviceName
                                : "Open Spotify on a playback device.";
                    }
                }))
                .exceptionally(error -> setError(error, false));
    }

    private void play(SpotifyTrack track) {
        if (this.actionPending) {
            return;
        }
        this.actionPending = true;
        this.status = "Starting " + trim(track.name, 24) + "...";
        request("POST", "/play", GSON.toJson(Map.of("uri", track.uri)))
                .thenRun(() -> Minecraft.getInstance().execute(() -> {
                    this.actionPending = false;
                    this.status = "Playback command sent.";
                    this.nextRefreshAt = 0;
                    refreshPlayback();
                }))
                .exceptionally(error -> setError(error, true));
    }

    private void command(String action) {
        if (this.actionPending) {
            return;
        }
        this.actionPending = true;
        String effectiveAction = "toggle".equals(action) && this.playback != null
                ? (this.playback.isPlaying ? "pause" : "play")
                : action;
        this.status = "play".equals(effectiveAction) ? "Resuming..." : "Sending command...";
        request("POST", "/command", GSON.toJson(Map.of("action", effectiveAction)))
                .thenRun(() -> Minecraft.getInstance().execute(() -> {
                    this.actionPending = false;
                    this.status = "Playback command sent.";
                    this.nextRefreshAt = 0;
                    refreshPlayback();
                }))
                .exceptionally(error -> setError(error, true));
    }

    private CompletableFuture<String> request(String method, String path, String body) {
        if (this.port < 1 || this.token.isBlank()) {
            return CompletableFuture.failedFuture(new IllegalStateException("HTR Launcher Spotify controls are unavailable."));
        }
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + this.port + path))
                .timeout(Duration.ofSeconds(6))
                .header("Authorization", "Bearer " + this.token);
        if (body == null) {
            request.GET();
        } else {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
        }
        return HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        JsonObject error = JsonParser.parseString(response.body()).getAsJsonObject();
                        throw new IllegalStateException(error.has("error")
                                ? error.get("error").getAsString()
                                : "Spotify returned HTTP " + response.statusCode());
                    }
                    return response.body();
                });
    }

    private Void setError(Throwable error, boolean action) {
        Minecraft.getInstance().execute(() -> {
            if (action) {
                this.actionPending = false;
            } else {
                this.playbackPending = false;
            }
            this.nextRefreshAt = System.currentTimeMillis() + PLAYBACK_REFRESH_INTERVAL_MS;
            Throwable cause = error.getCause() == null ? error : error.getCause();
            this.status = trim(cause.getMessage() == null ? "Spotify request failed." : cause.getMessage(), 48);
        });
        return null;
    }

    private static int parsePort(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 1) + "...";
    }

    private static final class SpotifyPlayback {
        boolean isPlaying;
        String deviceName;
        SpotifyTrack track;
    }

    private static final class SpotifyTrack {
        String uri;
        String name;
        String[] artists = new String[0];
    }
}
