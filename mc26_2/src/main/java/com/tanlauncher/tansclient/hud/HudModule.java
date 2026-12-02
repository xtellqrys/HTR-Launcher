package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.LinkedHashMap;
import java.util.Map;

public abstract class HudModule extends Module {
    private static final float MIN_SCALE = 0.5f;
    private static final float MAX_SCALE = 2.0f;
    private static final int TEXT_CACHE_SIZE = 64;
    private static final Identifier DEFAULT_FONT = Identifier.fromNamespaceAndPath("minecraft", "default");
    private static final Identifier UNIFORM_FONT = Identifier.fromNamespaceAndPath("minecraft", "uniform");
    private static final Identifier HTR_FONT = Identifier.fromNamespaceAndPath("tansclient", "inter");

    private int x = 8;
    private int y = 8;
    private float scale = 1.0f;
    private final NumberSetting opacity = addSetting(
            new NumberSetting("hud-opacity", "HUD opacity", "", 0.85, 0.0, 1.0, 0.05)
    );
    private final ColorSetting tint = addSetting(
            new ColorSetting("hud-tint", "HUD color tint", "", 0xFFFFFFFF)
    );
    private final ColorSetting backgroundColor = addSetting(
            new ColorSetting("hud-background-color", "HUD background color", "", 0x990B0D12)
    );
    private final NumberSetting cornerRadius = addSetting(
            new NumberSetting("hud-corner-radius", "HUD corner radius", "", 4, 0, 20, 1)
    );
    private final EnumSetting<BackgroundStyle> backgroundStyle = addSetting(
            new EnumSetting<>(
                    "hud-background",
                    "HUD background",
                    "Module default keeps existing per-module background options.",
                    BackgroundStyle.class,
                    BackgroundStyle.MODULE_DEFAULT
            )
    );
    private final EnumSetting<FontStyle> fontStyle = addSetting(
            new EnumSetting<>("hud-font", "HUD font", "", FontStyle.class, FontStyle.INTER)
    );
    private final EnumSetting<Anchor> anchor = addSetting(
            new EnumSetting<>("hud-anchor", "HUD anchor", "", Anchor.class, Anchor.TOP_LEFT)
    );
    private final Map<String, FormattedCharSequence> defaultTextCache = createTextCache();
    private final Map<String, FormattedCharSequence> uniformTextCache = createTextCache();
    private final Map<String, FormattedCharSequence> interTextCache = createTextCache();

    protected HudModule(String id, String name, String description, boolean isNew) {
        this(id, name, description, ModuleCategory.HUD, isNew);
    }

    protected HudModule(String id, String name, String description, ModuleCategory category, boolean isNew) {
        super(id, name, description, category, true, isNew, false);
    }

    public final int x() {
        return x;
    }

    public final int y() {
        return y;
    }

    public final float scale() {
        return scale;
    }

    public final Anchor anchor() {
        return anchor.value();
    }

    public final void setAnchor(Anchor anchor) {
        this.anchor.setValue(anchor);
    }

    public final BackgroundStyle backgroundStyle() {
        return backgroundStyle.value();
    }

    public final double opacity() {
        return opacity.value();
    }

    public final int cornerRadius() {
        return cornerRadius.value().intValue();
    }

    public final void moveTo(int x, int y) {
        setLayout(x, y, scale);
    }

    public final void moveToScreen(int screenX, int screenY, Minecraft client, float globalScale) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int elementWidth = renderedWidth(client, globalScale);
        int elementHeight = renderedHeight(client, globalScale);
        int boundedX = Math.clamp(screenX, 0, Math.max(0, screenWidth - elementWidth));
        int boundedY = Math.clamp(screenY, 0, Math.max(0, screenHeight - elementHeight));
        int nextX = switch (anchor.value()) {
            case TOP_LEFT, BOTTOM_LEFT -> boundedX;
            case TOP_RIGHT, BOTTOM_RIGHT -> Math.max(0, screenWidth - boundedX - elementWidth);
        };
        int nextY = switch (anchor.value()) {
            case TOP_LEFT, TOP_RIGHT -> boundedY;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> Math.max(0, screenHeight - boundedY - elementHeight);
        };
        moveTo(nextX, nextY);
    }

    public final void setScale(float scale) {
        setLayout(x, y, scale);
    }

    public final void setLayout(int x, int y, float scale) {
        if (x < 0 || y < 0) {
            throw new IllegalArgumentException("HUD module positions must be non-negative.");
        }
        if (!Float.isFinite(scale) || scale < MIN_SCALE || scale > MAX_SCALE) {
            throw new IllegalArgumentException("HUD module scale must be between 0.5 and 2.0.");
        }
        this.x = x;
        this.y = y;
        this.scale = scale;
    }

    public final int renderedWidth(Minecraft client) {
        return renderedWidth(client, 1.0f);
    }

    public final int renderedWidth(Minecraft client, float globalScale) {
        return Math.max(1, (int) Math.ceil(contentWidth(client) * scale * globalScale));
    }

    public final int renderedHeight(Minecraft client) {
        return renderedHeight(client, 1.0f);
    }

    public final int renderedHeight(Minecraft client, float globalScale) {
        return Math.max(1, (int) Math.ceil(contentHeight(client) * scale * globalScale));
    }

    public final int screenX(Minecraft client, float globalScale) {
        int width = client.getWindow().getGuiScaledWidth();
        int elementWidth = renderedWidth(client, globalScale);
        int position = switch (anchor.value()) {
            case TOP_LEFT, BOTTOM_LEFT -> x;
            case TOP_RIGHT, BOTTOM_RIGHT -> width - x - elementWidth;
        };
        return Math.clamp(position, 0, Math.max(0, width - elementWidth));
    }

    public final int screenY(Minecraft client, float globalScale) {
        int height = client.getWindow().getGuiScaledHeight();
        int elementHeight = renderedHeight(client, globalScale);
        int position = switch (anchor.value()) {
            case TOP_LEFT, TOP_RIGHT -> y;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> height - y - elementHeight;
        };
        return Math.clamp(position, 0, Math.max(0, height - elementHeight));
    }

    public final boolean contains(Minecraft client, double mouseX, double mouseY) {
        return contains(client, mouseX, mouseY, 1.0f);
    }

    public final boolean contains(Minecraft client, double mouseX, double mouseY, float globalScale) {
        int screenX = screenX(client, globalScale);
        int screenY = screenY(client, globalScale);
        return mouseX >= screenX && mouseX < screenX + renderedWidth(client, globalScale)
                && mouseY >= screenY && mouseY < screenY + renderedHeight(client, globalScale);
    }

    public final void render(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        render(client, graphics, tickDelta, 1.0f);
    }

    public final void render(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta, float globalScale) {
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(screenX(client, globalScale), screenY(client, globalScale));
            float effectiveScale = scale * globalScale;
            graphics.pose().scale(effectiveScale, effectiveScale);
            if (backgroundStyle.value() == BackgroundStyle.SOLID) {
                HudDrawing.solidBackground(this, graphics, contentWidth(client), contentHeight(client));
            }
            renderContent(client, graphics, tickDelta);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    public final int styledColor(int color) {
        int tintColor = tint.value();
        int alpha = Math.round(((color >>> 24) & 0xFF)
                * (opacity.value().floatValue())
                * (((tintColor >>> 24) & 0xFF) / 255.0f));
        int red = (((color >>> 16) & 0xFF) * ((tintColor >>> 16) & 0xFF) + 127) / 255;
        int green = (((color >>> 8) & 0xFF) * ((tintColor >>> 8) & 0xFF) + 127) / 255;
        int blue = ((color & 0xFF) * (tintColor & 0xFF) + 127) / 255;
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    public final int themeAwareColor(ColorSetting setting) {
        return setting.value().equals(setting.defaultValue()) ? UiTheme.ACCENT : setting.value();
    }

    public final int styledBackgroundColor() {
        return styledColor(backgroundColor.value());
    }

    public final FormattedCharSequence formattedText(String text) {
        Map<String, FormattedCharSequence> cache = switch (fontStyle.value()) {
            case UNIFORM -> uniformTextCache;
            case INTER -> interTextCache;
            case DEFAULT -> defaultTextCache;
        };
        Identifier font = fontIdentifier();
        return cache.computeIfAbsent(text, value -> Component.literal(value)
                .withStyle(style -> style.withFont(new FontDescription.Resource(font)))
                .getVisualOrderText());
    }

    public final Component styledComponent(Component component) {
        Identifier font = fontIdentifier();
        return component.copy().withStyle(style -> style.withFont(new FontDescription.Resource(font)));
    }

    private Identifier fontIdentifier() {
        return switch (fontStyle.value()) {
            case UNIFORM -> UNIFORM_FONT;
            case INTER -> HTR_FONT;
            case DEFAULT -> DEFAULT_FONT;
        };
    }

    private static Map<String, FormattedCharSequence> createTextCache() {
        return new LinkedHashMap<>(TEXT_CACHE_SIZE, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, FormattedCharSequence> eldest) {
                return size() > TEXT_CACHE_SIZE;
            }
        };
    }

    public enum Anchor {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    public enum BackgroundStyle {
        MODULE_DEFAULT,
        NONE,
        SOLID
    }

    public enum FontStyle {
        DEFAULT,
        UNIFORM,
        INTER
    }

    protected abstract int contentWidth(Minecraft client);

    protected abstract int contentHeight(Minecraft client);

    protected abstract void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta);
}
