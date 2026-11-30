package com.tanlauncher.tansclient.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public record ThemeConfig(
        int primaryColor,
        int accentColor,
        int backgroundColor,
        int cornerRadius,
        int gradientStartColor,
        int gradientEndColor,
        String fontFamily,
        boolean blurEnabled
) {
    private static final String DEFAULT_FONT = "minecraft:default";
    private static final ThemeConfig DEFAULTS = new ThemeConfig(
            0xFFB69CFF,
            0xFFB69CFF,
            0xFF111318,
            12,
            0xFF111318,
            0xFF201D29,
            DEFAULT_FONT,
            true
    );

    public ThemeConfig(int primaryColor, int accentColor, int backgroundColor, int cornerRadius) {
        this(
                primaryColor,
                accentColor,
                backgroundColor,
                cornerRadius,
                backgroundColor,
                mix(backgroundColor, primaryColor, 0.12),
                DEFAULT_FONT,
                true
        );
    }

    public static ThemeConfig load(Path path, Logger logger) {
        if (!Files.isRegularFile(path)) {
            return DEFAULTS;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path));
            if (!parsed.isJsonObject()) {
                logger.warn("Ignoring malformed HTR theme configuration.");
                return DEFAULTS;
            }
            JsonObject root = parsed.getAsJsonObject();
            int primaryColor = color(root, "primaryColor", DEFAULTS.primaryColor(), logger);
            int backgroundColor = color(root, "backgroundColor", DEFAULTS.backgroundColor(), logger);
            return new ThemeConfig(
                    primaryColor,
                    color(root, "accentColor", DEFAULTS.accentColor(), logger),
                    backgroundColor,
                    cornerRadius(root, logger),
                    color(root, "gradientStart", backgroundColor, logger),
                    color(root, "gradientEnd", mix(backgroundColor, primaryColor, 0.12), logger),
                    fontFamily(root, logger),
                    blurEnabled(root, logger)
            );
        } catch (IOException | JsonParseException | IllegalStateException error) {
            logger.warn("Could not read HTR theme configuration; default colors will be used.", error);
            return DEFAULTS;
        }
    }

    public static ThemeConfig defaults() {
        return DEFAULTS;
    }

    public void save(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        JsonObject json = new JsonObject();
        json.add("primaryColor", new JsonPrimitive(toHex(primaryColor)));
        json.add("accentColor", new JsonPrimitive(toHex(accentColor)));
        json.add("backgroundColor", new JsonPrimitive(toHex(backgroundColor)));
        json.addProperty("cornerRadius", cornerRadius);
        json.add("gradientStart", new JsonPrimitive(toHex(gradientStartColor)));
        json.add("gradientEnd", new JsonPrimitive(toHex(gradientEndColor)));
        json.addProperty("fontFamily", fontFamily);
        json.addProperty("blurEnabled", blurEnabled);
        Files.writeString(path, json.toString() + System.lineSeparator());
    }

    private static String toHex(int color) {
        return String.format(java.util.Locale.ROOT, "#%06X", color & 0x00FFFFFF);
    }

    private static int color(JsonObject root, String key, int fallback, Logger logger) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return fallback;
        }
        String value = element.getAsString();
        if (!value.matches("#[0-9a-fA-F]{6}")) {
            logger.warn("Ignoring invalid HTR theme color '{}'.", key);
            return fallback;
        }
        return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
    }

    private static String fontFamily(JsonObject root, Logger logger) {
        JsonElement element = root.get("fontFamily");
        if (element == null) {
            return DEFAULTS.fontFamily();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            if (value.equals("minecraft:default") || value.equals("minecraft:uniform")) {
                return value;
            }
        }
        logger.warn("Ignoring unsupported HTR theme font family.");
        return DEFAULTS.fontFamily();
    }

    private static boolean blurEnabled(JsonObject root, Logger logger) {
        JsonElement element = root.get("blurEnabled");
        if (element == null) {
            return DEFAULTS.blurEnabled();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        logger.warn("Ignoring invalid HTR theme blur setting.");
        return DEFAULTS.blurEnabled();
    }

    private static int cornerRadius(JsonObject root, Logger logger) {
        JsonElement element = root.get("cornerRadius");
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return DEFAULTS.cornerRadius();
        }
        int value;
        try {
            value = element.getAsInt();
        } catch (NumberFormatException error) {
            logger.warn("Ignoring invalid HTR theme corner radius.", error);
            return DEFAULTS.cornerRadius();
        }
        if (value < 2 || value > 20) {
            logger.warn("Ignoring out-of-range HTR theme corner radius.");
            return DEFAULTS.cornerRadius();
        }
        return value;
    }

    private static int mix(int first, int second, double amount) {
        int red = (int) (((first >> 16) & 0xFF) * (1 - amount) + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1 - amount) + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }
}
