package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.util.FrameBenchmark;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class PerformanceBenchmarkScreen extends Screen {
    private final Screen parent;
    private int panelLeft;
    private int panelWidth;
    private String status = "";

    public PerformanceBenchmarkScreen(Screen parent) {
        super(Component.literal("HTR FPS benchmark"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(600, this.width - 32);
        panelLeft = (this.width - panelWidth) / 2;
        int buttonY = this.height - 46;
        Button startButton = Button.builder(Component.literal("Start 30-second test"), button -> {
                    if (TansClient.startPerformanceBenchmark()) {
                        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), null);
                    } else {
                        status = "Join a Minecraft world before starting the test.";
                    }
                })
                .bounds(panelLeft, buttonY, 180, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        startButton.active = Minecraft.getInstance().player != null
                && WaypointStore.currentContext(Minecraft.getInstance()).isPresent()
                && !TansClient.performanceBenchmark().isArmed();
        addRenderableWidget(startButton);
        Button cancelButton = Button.builder(Component.literal("Cancel"), button -> {
                    TansClient.performanceBenchmark().cancel();
                    status = "Benchmark cancelled.";
                })
                .bounds(panelLeft + 188, buttonY, 84, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        cancelButton.active = TansClient.performanceBenchmark().isArmed();
        addRenderableWidget(cancelButton);
        addRenderableWidget(Button.builder(Component.literal("Clear results"), button -> {
                    try {
                        TansClient.clearPerformanceHistory();
                        status = "Benchmark results cleared.";
                    } catch (IOException error) {
                        status = "Could not clear results: " + error.getMessage();
                    }
                })
                .bounds(panelLeft + 280, buttonY, 112, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                .bounds(panelLeft + panelWidth - 82, buttonY, 82, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, UiTheme.withAlpha(UiTheme.BG, 0x99));
        UiShape.rounded(graphics, panelLeft - 12, 38, panelLeft + panelWidth + 12,
                this.height - 30, UiTheme.BORDER, UiTheme.RADIUS_LARGE);
        UiShape.rounded(graphics, panelLeft - 11, 39, panelLeft + panelWidth + 11,
                this.height - 31, UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        graphics.text(this.font, "HTR FPS benchmark", panelLeft, 58, UiTheme.TEXT);
        graphics.text(this.font,
                "Measures rendered world frames for 30 seconds; menus and loading pauses are excluded.",
                panelLeft, 80, UiTheme.TEXT_SECONDARY);
        graphics.text(this.font,
                "For a fair comparison, use the same world, location, render distance, and graphics settings.",
                panelLeft, 96, UiTheme.TEXT_MUTED);

        FrameBenchmark benchmark = TansClient.performanceBenchmark();
        if (benchmark.isArmed()) {
            String state = benchmark.isRunning()
                    ? String.format(Locale.ROOT, "Test in progress: %.0f%%. Close this menu to resume sampling.",
                            benchmark.progress() * 100)
                    : "Test ready; return to the same world. Sampling starts on its next rendered frame.";
            graphics.text(this.font, state, panelLeft, 132, UiTheme.ACCENT);
        } else {
            graphics.text(this.font,
                    "Start the test to return to the world. The timer begins with gameplay rendering.",
                    panelLeft, 132, UiTheme.TEXT_SECONDARY);
        }

        List<FrameBenchmark.Snapshot> results = TansClient.performanceHistory();
        graphics.text(this.font, "Recent results", panelLeft, 172, UiTheme.TEXT);
        if (results.isEmpty()) {
            graphics.text(this.font, "No benchmark results yet.", panelLeft, 196, UiTheme.TEXT_MUTED);
        } else {
            int rowY = 196;
            for (int index = 0; index < results.size(); index++) {
                FrameBenchmark.Snapshot result = results.get(index);
                graphics.text(this.font, (index == 0 ? "Latest" : "Previous") + " · " + result.context(),
                        panelLeft, rowY, UiTheme.TEXT_SECONDARY);
                graphics.text(this.font, String.format(Locale.ROOT,
                                "Average %.1f FPS  |  1%% low %.1f FPS  |  %.1f sec  |  %,d frames",
                                result.averageFps(), result.onePercentLowFps(),
                                result.measuredMillis() / 1000.0, result.frameCount()),
                        panelLeft + 10, rowY + 16, UiTheme.TEXT_MUTED);
                rowY += 48;
            }
        }
        if (!status.isBlank()) {
            graphics.text(this.font, status, panelLeft, this.height - 72,
                    status.startsWith("Could not") ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }
}
