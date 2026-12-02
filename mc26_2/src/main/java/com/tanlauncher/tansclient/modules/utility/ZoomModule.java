package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;

public final class ZoomModule extends Module {
    private static ZoomModule instance;
    private final NumberSetting multiplier = addSetting(
            new NumberSetting("multiplier", "Zoom multiplier", "", 4.0, 2.0, 8.0, 0.5)
    );
    private final NumberSetting transition = addSetting(
            new NumberSetting("transition-ms", "Transition duration", "Time to ease in and out.",
                    160.0, 50.0, 400.0, 10.0)
    );
    private float currentMultiplier = 1.0f;
    private long lastUpdateAt;

    public ZoomModule() {
        super("zoom", "Zoom", "Smoothly zooms the camera while the Zoom key is held.",
                ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static ZoomModule instance() {
        return instance;
    }

    public float multiplier() {
        return currentMultiplier;
    }

    public void tick(boolean keyDown) {
        updateZoom(isEnabled() && keyDown, System.currentTimeMillis());
    }

    public float updateZoom(boolean keyDown, long nowMillis) {
        float target = isEnabled() && keyDown ? multiplier.value().floatValue() : 1.0f;
        long elapsed = lastUpdateAt == 0 ? 0 : Math.max(0, nowMillis - lastUpdateAt);
        lastUpdateAt = nowMillis;
        float progress = Math.min(1.0f, elapsed / transition.value().floatValue());
        currentMultiplier += (target - currentMultiplier) * progress;
        if (Math.abs(target - currentMultiplier) < 0.001f) {
            currentMultiplier = target;
        }
        return currentMultiplier;
    }

    @Override
    protected void onDisable() {
        currentMultiplier = 1.0f;
        lastUpdateAt = 0;
    }
}
