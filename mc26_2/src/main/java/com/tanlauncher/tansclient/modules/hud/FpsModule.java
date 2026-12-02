package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class FpsModule extends HudModule {
    private final StringSetting label = addSetting(new StringSetting("label", "Label", "", "FPS", 24));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));
    private final BooleanSetting showMinAverage = addSetting(new BooleanSetting("show-min-average", "Show min/average", "", false));

    private long sampleWindowStartedAt;
    private long nextSampleAt;
    private long nextTextAt;
    private int sampleCount;
    private int sampleTotal;
    private int sampleMinimum = Integer.MAX_VALUE;
    private String cachedText = "FPS";
    private int cachedWidth = 28;

    public FpsModule() {
        super("fps", "FPS", "Shows the current frame rate.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateText(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateText(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color.value(), false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        int fps = client.getFps();
        if (sampleWindowStartedAt == 0 || now - sampleWindowStartedAt >= 1_000) {
            sampleWindowStartedAt = now;
            sampleCount = 0;
            sampleTotal = 0;
            sampleMinimum = Integer.MAX_VALUE;
        }
        if (now >= nextSampleAt) {
            sampleCount++;
            sampleTotal += fps;
            sampleMinimum = Math.min(sampleMinimum, fps);
            nextSampleAt = now + 250;
        }
        if (now < nextTextAt) {
            return;
        }
        if (showMinAverage.value() && sampleCount > 0) {
            cachedText = label.value() + ": " + fps + "  " + sampleMinimum + "/" + sampleTotal / sampleCount;
        } else {
            cachedText = label.value() + ": " + fps;
        }
        cachedWidth = client.font.width(cachedText);
        nextTextAt = now + 200;
    }
}
