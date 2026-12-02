package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.config.ThemeConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class UiTheme {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Identifier INTER_FONT = Identifier.fromNamespaceAndPath("tansclient", "inter");
    private static ThemeConfig currentTheme = ThemeConfig.defaults();
    public static int BG = 0xFF111318;
    public static int GRADIENT_START = 0xFF111318;
    public static int GRADIENT_MIDDLE = 0xFF79A9E8;
    public static int GRADIENT_END = 0xFF1E252E;
    public static int GRADIENT_ANGLE = 135;
    public static boolean BLUR_ENABLED = true;
    public static boolean REDUCE_MOTION;
    public static int BLUR_RADIUS = 18;
    public static FontDescription FONT = FontDescription.DEFAULT;
    public static int PANEL = 0xF011141B;
    public static int HEADER = 0xF0191D26;
    public static int SIDEBAR = 0xD91A1E27;
    public static int CARD = 0xD9232731;
    public static int CARD_HOVER = 0xE02C313D;
    public static int BORDER = 0xFF3B414D;
    public static int BACKDROP = 0x52000000;
    public static int SHADOW = 0x66000000;
    public static int TEXT = 0xFFF2F3F6;
    public static int TEXT_SECONDARY = 0xFFADB4C0;
    public static int TEXT_MUTED = 0xFF818A98;
    public static int ACCENT = 0xFF79A9E8;
    public static int ACCENT_2 = 0xFF79A9E8;
    public static int SUCCESS = 0xFF66D49B;
    public static int DANGER = 0xFFFF7A7A;
    public static int LOCKED = 0xFF818A98;
    public static final int CONTROL_HEIGHT = 20;
    public static final int SMALL_CONTROL_HEIGHT = 18;
    public static int RADIUS_SMALL = 4;
    public static int RADIUS_LARGE = 12;
    public static int RADIUS_PANEL = 16;
    public static final int ICON_SMALL = 14;
    public static final int ICON_MEDIUM = 24;
    public static final int ICON_LARGE = 36;
    public static int FONT_DISPLAY = 40;
    public static int FONT_PAGE_TITLE = 28;
    public static int FONT_TITLE = 16;
    public static int FONT_HEADING = 20;
    public static int FONT_BODY = 14;
    public static int FONT_CAPTION = 12;
    public static int FONT_SMALL = 11;
    public static int HOVER_TRANSITION_MILLIS = 120;
    public static int MOTION_NORMAL_MILLIS = 200;
    public static int MOTION_SLOW_MILLIS = 300;
    public static int SPACE_1 = 4;
    public static int SPACE_2 = 8;
    public static int SPACE_3 = 12;
    public static int SPACE_4 = 16;
    public static int SPACE_5 = 24;
    public static int SPACE_6 = 32;
    public static int SPACE_7 = 48;

    public static void apply(ThemeConfig theme) {
        currentTheme = theme;
        int background = theme.backgroundColor() & 0x00FFFFFF;
        int accent = theme.accentColor() & 0x00FFFFFF;
        ThemeConfig.DesignTokens tokens = theme.designTokens();
        ThemeConfig.Glass glass = tokens.glass();
        ThemeConfig.TypeSizes type = tokens.typography().sizes();
        ThemeConfig.Radii radii = tokens.radii();
        ThemeConfig.Spacing spacing = tokens.spacing();

        GRADIENT_START = theme.gradientStartColor();
        GRADIENT_MIDDLE = theme.gradientMiddleColor();
        GRADIENT_END = theme.gradientEndColor();
        GRADIENT_ANGLE = theme.gradientAngle();
        BG = theme.backgroundColor();
        BLUR_ENABLED = theme.blurEnabled() && glass.blurRadius() > 0;
        REDUCE_MOTION = theme.reduceMotion();
        BLUR_RADIUS = BLUR_ENABLED ? glass.blurRadius() : 0;
        FONT = resolveFont(theme.fontFamily());
        PANEL = withAlpha(background, alpha(glass.surfaceOpacity()));
        HEADER = withAlpha(mix(background, theme.primaryColor() & 0x00FFFFFF, 0.12),
                alpha(glass.strongSurfaceOpacity()));
        SIDEBAR = withAlpha(mix(background, accent, 0.08), alpha(glass.subtleSurfaceOpacity()));
        CARD = withAlpha(mix(background, accent, 0.06), alpha(glass.subtleSurfaceOpacity()));
        CARD_HOVER = withAlpha(mix(background, accent, 0.18), alpha(glass.strongSurfaceOpacity()));
        BORDER = withAlpha(mix(background, accent, 0.42), alpha(glass.borderOpacity()));
        BACKDROP = withAlpha(mix(background, theme.primaryColor() & 0x00FFFFFF, 0.08),
                alpha(Math.max(28, glass.subtleSurfaceOpacity() / 2)));
        SHADOW = withAlpha(0x000000, alpha(glass.shadowOpacity()));
        ACCENT = theme.gradientMiddleColor();
        ACCENT_2 = theme.accentColor();
        SUCCESS = theme.successColor();
        DANGER = theme.dangerColor();
        RADIUS_LARGE = theme.cornerRadius();
        RADIUS_SMALL = radii.sm();
        RADIUS_PANEL = radii.panel();
        FONT_DISPLAY = type.display();
        FONT_PAGE_TITLE = type.pageTitle();
        FONT_TITLE = type.title();
        FONT_HEADING = type.heading();
        FONT_BODY = type.body();
        FONT_CAPTION = type.caption();
        FONT_SMALL = type.small();
        HOVER_TRANSITION_MILLIS = tokens.motion().fast();
        MOTION_NORMAL_MILLIS = tokens.motion().normal();
        MOTION_SLOW_MILLIS = tokens.motion().slow();
        SPACE_1 = spacing.xs();
        SPACE_2 = spacing.sm();
        SPACE_3 = spacing.md();
        SPACE_4 = spacing.lg();
        SPACE_5 = spacing.xl();
        SPACE_6 = spacing.xxl();
        SPACE_7 = spacing.xxxl();

        if (luminance(background) > 0.58) {
            TEXT = 0xFF20232B;
            TEXT_SECONDARY = 0xFF4A5260;
            TEXT_MUTED = 0xFF687283;
        } else {
            TEXT = 0xFFF2F3F6;
            TEXT_SECONDARY = 0xFFADB4C0;
            TEXT_MUTED = 0xFF818A98;
        }
        LOCKED = TEXT_MUTED;
    }

    public static ThemeConfig currentTheme() {
        return currentTheme;
    }

    public static Component text(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(FONT));
    }

    public static Component text(Component text) {
        return text.copy().withStyle(style -> style.withFont(FONT));
    }

    private static FontDescription resolveFont(String fontFamily) {
        Identifier fontIdentifier;
        try {
            fontIdentifier = Identifier.parse(fontFamily);
        } catch (IllegalArgumentException error) {
            LOGGER.warn("Invalid HTR font identifier; using Minecraft's default font.", error);
            return FontDescription.DEFAULT;
        }
        if (!INTER_FONT.equals(fontIdentifier)) {
            return new FontDescription.Resource(fontIdentifier);
        }

        try (InputStream jsonStream = UiTheme.class.getResourceAsStream(
                     "/assets/tansclient/font/inter.json");
             InputStream fontStream = UiTheme.class.getResourceAsStream(
                     "/assets/tansclient/font/inter/InterVariable.ttf")) {
            if (jsonStream == null || fontStream == null) {
                throw new IOException("Bundled Inter font resources are missing.");
            }

            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(jsonStream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");
            if (providers == null) {
                throw new IllegalStateException("Inter font definition has no providers.");
            }
            boolean hasInter = false;
            boolean hasVanillaFallback = false;
            for (JsonElement element : providers) {
                JsonObject provider = element.getAsJsonObject();
                JsonElement typeValue = provider.get("type");
                if (typeValue == null || !typeValue.isJsonPrimitive()) {
                    throw new IllegalStateException("Inter font provider has no valid type.");
                }
                String type = typeValue.getAsString();
                JsonElement file = provider.get("file");
                JsonElement id = provider.get("id");
                hasInter |= type.equals("ttf")
                        && file != null
                        && file.isJsonPrimitive()
                        && file.getAsString().equals("tansclient:inter/InterVariable.ttf");
                hasVanillaFallback |= type.equals("reference")
                        && id != null
                        && id.isJsonPrimitive()
                        && id.getAsString().equals("minecraft:default");
            }
            if (!hasInter || !hasVanillaFallback) {
                throw new IllegalStateException("Inter font definition is missing its provider or vanilla fallback.");
            }

            Font font = Font.createFont(Font.TRUETYPE_FONT, fontStream);
            if (font.canDisplayUpTo("HTR Launcher 0123456789 AaZz?!-") >= 0) {
                throw new FontFormatException("Inter is missing required launcher glyphs.");
            }
            return new FontDescription.Resource(fontIdentifier);
        } catch (IOException | FontFormatException | IllegalStateException | JsonParseException error) {
            LOGGER.warn("HTR Inter font could not be loaded; using Minecraft's default font.", error);
            return FontDescription.DEFAULT;
        }
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static int alpha(int opacityPercent) {
        return Math.max(0, Math.min(255, Math.round(opacityPercent * 255.0F / 100.0F)));
    }

    private static int mix(int first, int second, double amount) {
        int red = (int) (((first >> 16) & 0xFF) * (1 - amount) + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1 - amount) + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return (red << 16) | (green << 8) | blue;
    }

    private static double luminance(int color) {
        double red = ((color >> 16) & 0xFF) / 255.0;
        double green = ((color >> 8) & 0xFF) / 255.0;
        double blue = (color & 0xFF) / 255.0;
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
    }

    private UiTheme() {}
}
