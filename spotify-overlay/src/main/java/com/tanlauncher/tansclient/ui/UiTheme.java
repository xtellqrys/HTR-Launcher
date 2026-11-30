package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.config.ThemeConfig;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class UiTheme {
    private static ThemeConfig currentTheme = ThemeConfig.defaults();
    public static int GRADIENT_START = 0xFF111318;
    public static int GRADIENT_END = 0xFF201D29;
    public static boolean BLUR_ENABLED = true;
    public static FontDescription FONT = FontDescription.DEFAULT;
    public static int PANEL = 0xF011141B;
    public static int HEADER = 0xF0191D26;
    public static int SIDEBAR = 0xD91A1E27;
    public static int CARD = 0xD9232731;
    public static int CARD_HOVER = 0xE02C313D;
    public static int BORDER = 0xFF3B414D;
    public static int BACKDROP = 0x52000000;
    public static int TEXT = 0xFFF2F3F6;
    public static int TEXT_SECONDARY = 0xFFADB4C0;
    public static int TEXT_MUTED = 0xFF818A98;
    public static int ACCENT = 0xFF79A9E8;
    public static final int SUCCESS = 0xFF258A63;
    public static final int DANGER = 0xFFA52749;
    public static final int LOCKED = 0xFF717783;
    public static final int CONTROL_HEIGHT = 24;
    public static final int SMALL_CONTROL_HEIGHT = 20;
    public static int RADIUS_SMALL = 4;
    public static int RADIUS_LARGE = 8;
    public static final int ICON_SMALL = 14;
    public static final int ICON_MEDIUM = 24;
    public static final int ICON_LARGE = 36;
    public static final int FONT_TITLE = 16;
    public static final int FONT_HEADING = 12;
    public static final int FONT_BODY = 9;
    public static final int FONT_CAPTION = 8;
    public static final int HOVER_TRANSITION_MILLIS = 120;
    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;
    public static final int SPACE_5 = 24;

    public static void apply(ThemeConfig theme) {
        currentTheme = theme;
        int background = theme.backgroundColor() & 0x00FFFFFF;
        int accent = theme.accentColor() & 0x00FFFFFF;
        GRADIENT_START = theme.gradientStartColor();
        GRADIENT_END = theme.gradientEndColor();
        BLUR_ENABLED = theme.blurEnabled();
        FONT = new FontDescription.Resource(Identifier.parse(theme.fontFamily()));
        PANEL = 0xF0000000 | background;
        HEADER = 0xF8000000 | mix(background, theme.primaryColor() & 0x00FFFFFF, 0.12);
        SIDEBAR = 0xD9000000 | mix(background, accent, 0.08);
        CARD = 0xD9000000 | mix(background, accent, 0.06);
        CARD_HOVER = 0xE0000000 | mix(background, accent, 0.18);
        BORDER = 0xFF000000 | mix(background, accent, 0.42);
        BACKDROP = 0x52000000 | mix(background, theme.primaryColor() & 0x00FFFFFF, 0.08);
        ACCENT = theme.accentColor();
        RADIUS_LARGE = theme.cornerRadius();
        RADIUS_SMALL = Math.max(2, theme.cornerRadius() / 2);

        if (luminance(background) > 0.58) {
            TEXT = 0xFF20232B;
            TEXT_SECONDARY = 0xFF4A5260;
            TEXT_MUTED = 0xFF687283;
        } else {
            TEXT = 0xFFF2F3F6;
            TEXT_SECONDARY = 0xFFADB4C0;
            TEXT_MUTED = 0xFF818A98;
        }
    }

    public static ThemeConfig currentTheme() {
        return currentTheme;
    }

    public static Component text(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(FONT));
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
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
