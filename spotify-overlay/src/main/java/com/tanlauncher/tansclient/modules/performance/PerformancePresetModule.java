package com.tanlauncher.tansclient.modules.performance;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

public final class PerformancePresetModule extends Module {
    private static PerformancePresetModule instance;
    private final EnumSetting<ParticleStatus> particles = addSetting(new EnumSetting<>(
            "particles",
            "Particle quality",
            "Temporarily changes Minecraft's particle quality while this preset is enabled.",
            ParticleStatus.class,
            ParticleStatus.DECREASED
    ));
    private final NumberSetting renderDistance = addSetting(new NumberSetting(
            "render-distance",
            "Render distance",
            "Temporarily lowers view distance while this preset is enabled.",
            12.0,
            2.0,
            32.0,
            2.0,
            " chunks"
    ));
    private ParticleStatus previousParticles;
    private ParticleStatus appliedParticles;
    private Integer previousRenderDistance;
    private Integer appliedRenderDistance;

    public PerformancePresetModule() {
        super("performance-preset", "FPS Preset",
                "Temporarily reduces particle quality and restores the previous game option when disabled.",
                ModuleCategory.PERFORMANCE, false, false, false);
        instance = this;
    }

    public static PerformancePresetModule instance() {
        return instance;
    }

    public void tick() {
        if (!isEnabled()) {
            return;
        }
        ParticleStatus current = Minecraft.getInstance().options.particles().get();
        if (appliedParticles != null && current != appliedParticles) {
            previousParticles = current;
        }
        Integer currentRenderDistance = Minecraft.getInstance().options.renderDistance().get();
        if (appliedRenderDistance != null && !currentRenderDistance.equals(appliedRenderDistance)) {
            previousRenderDistance = currentRenderDistance;
        }
        applySelectedParticles();
        applySelectedRenderDistance();
    }

    @Override
    protected void onEnable() {
        Minecraft client = Minecraft.getInstance();
        previousParticles = client.options.particles().get();
        previousRenderDistance = client.options.renderDistance().get();
        applySelectedParticles();
        applySelectedRenderDistance();
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        if (previousParticles != null && appliedParticles != null
                && client.options.particles().get() == appliedParticles) {
            client.options.particles().set(previousParticles);
            client.options.save();
        }
        if (previousRenderDistance != null && appliedRenderDistance != null
                && client.options.renderDistance().get().equals(appliedRenderDistance)) {
            client.options.renderDistance().set(previousRenderDistance);
            client.options.save();
        }
        previousParticles = null;
        appliedParticles = null;
        previousRenderDistance = null;
        appliedRenderDistance = null;
    }

    private void applySelectedParticles() {
        Minecraft client = Minecraft.getInstance();
        ParticleStatus target = particles.value();
        if (client.options.particles().get() != target) {
            client.options.particles().set(target);
            client.options.save();
        }
        appliedParticles = target;
    }

    private void applySelectedRenderDistance() {
        Minecraft client = Minecraft.getInstance();
        int target = renderDistance.value().intValue();
        int current = client.options.renderDistance().get();
        if (current > target) {
            client.options.renderDistance().set(target);
            client.options.save();
        }
        appliedRenderDistance = Math.min(current, target);
    }
}
