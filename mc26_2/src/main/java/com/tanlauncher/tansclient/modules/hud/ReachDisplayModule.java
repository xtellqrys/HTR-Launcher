package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

public final class ReachDisplayModule extends HudModule {
    private final NumberSetting decimals = addSetting(
            new NumberSetting("decimals", "Decimal places", "", 2, 0, 2, 1)
    );
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));

    private static volatile double lastConfirmedDistance = -1;
    private static volatile boolean active;
    private String cachedText = "Reach: --";
    private int cachedWidth = 56;
    private long nextUpdateAt;

    public ReachDisplayModule() {
        super("reach-display", "Reach Display", "Shows the distance to the last server-confirmed hit.", ModuleCategory.SERVER, false);
    }

    public static void recordConfirmedHit(double distance) {
        if (active && Double.isFinite(distance) && distance >= 0) {
            lastConfirmedDistance = distance;
        }
    }

    @Override
    protected void onEnable() {
        lastConfirmedDistance = -1;
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
        lastConfirmedDistance = -1;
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
        if (now < nextUpdateAt) {
            return;
        }
        double distance = lastConfirmedDistance;
        cachedText = distance < 0
                ? "Reach: --"
                : String.format(Locale.ROOT, "Reach: %." + decimals.value().intValue() + "f", distance);
        cachedWidth = client.font.width(cachedText);
        nextUpdateAt = now + 250;
    }
}
