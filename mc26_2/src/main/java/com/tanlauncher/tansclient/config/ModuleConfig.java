package com.tanlauncher.tansclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.Setting;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

public final class ModuleConfig {
    private static final int SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ModuleConfig() {}

    public static boolean load(Path path, ModuleManager manager, Logger logger) throws IOException {
        return load(path, manager, null, logger);
    }

    public static boolean load(
            Path path,
            ModuleManager manager,
            ClientPreferences preferences,
            Logger logger
    ) throws IOException {
        if (!Files.isRegularFile(path)) {
            return false;
        }

        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        } catch (JsonParseException error) {
            logger.warn("Ignoring malformed HTR Client Mod module configuration.", error);
            return false;
        }
        if (!parsed.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod module configuration with a non-object root.");
            return false;
        }

        JsonObject root = parsed.getAsJsonObject();
        if (!root.has("schemaVersion") || !root.get("schemaVersion").isJsonPrimitive()
                || !root.getAsJsonPrimitive("schemaVersion").isNumber()
                || root.get("schemaVersion").getAsInt() != SCHEMA_VERSION) {
            logger.warn("Ignoring unsupported HTR Client Mod module configuration schema.");
            return false;
        }
        JsonElement modulesElement = root.get("modules");
        if (modulesElement == null || !modulesElement.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod module configuration without a modules object.");
            return false;
        }
        if (preferences != null && root.has("preferences")) {
            try {
                preferences.loadJson(root.get("preferences"));
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid HTR Client Mod preferences.", error);
            }
        }

        JsonObject modulesJson = modulesElement.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : modulesJson.entrySet()) {
            Module module = manager.find(entry.getKey()).orElse(null);
            if (module == null) {
                logger.debug("Ignoring settings for unknown module '{}'.", entry.getKey());
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                logger.warn("Ignoring invalid configuration for module '{}'.", module.id());
                continue;
            }

            JsonObject moduleJson = entry.getValue().getAsJsonObject();
            loadEnabled(module, moduleJson, logger);
            loadFavorite(module, moduleJson, logger);
            loadSettings(module, moduleJson, logger);
            if (module instanceof HudModule hudModule) {
                loadHudPosition(hudModule, moduleJson, logger);
            }
        }
        return true;
    }

    private static void loadFavorite(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement favorite = moduleJson.get("favorite");
        if (favorite == null) {
            return;
        }
        if (!favorite.isJsonPrimitive() || !favorite.getAsJsonPrimitive().isBoolean()) {
            logger.warn("Ignoring invalid favorite state for module '{}'.", module.id());
            return;
        }
        module.setFavorite(favorite.getAsBoolean());
    }

    private static void loadHudPosition(HudModule module, JsonObject moduleJson, Logger logger) {
        JsonElement hudElement = moduleJson.get("hud");
        if (hudElement == null) {
            return;
        }
        if (!hudElement.isJsonObject()) {
            logger.warn("Ignoring invalid HUD layout for module '{}'.", module.id());
            return;
        }

        JsonObject hudJson = hudElement.getAsJsonObject();
        try {
            JsonElement x = hudJson.get("x");
            JsonElement y = hudJson.get("y");
            JsonElement scale = hudJson.get("scale");
            int nextX = isNumber(x) ? readPosition(x) : module.x();
            int nextY = isNumber(y) ? readPosition(y) : module.y();
            float nextScale = readOptionalScale(scale, module.scale());
            module.setLayout(nextX, nextY, nextScale);
        } catch (IllegalArgumentException error) {
            logger.warn("Ignoring invalid HUD layout for module '{}'.", module.id(), error);
        }
    }

    private static int readPosition(JsonElement value) {
        double position = value.getAsDouble();
        if (!Double.isFinite(position) || position < 0 || position > Integer.MAX_VALUE
                || position != Math.rint(position)) {
            throw new IllegalArgumentException("HUD position must be a non-negative integer.");
        }
        return (int) position;
    }

    private static float readScale(JsonElement value) {
        if (!isNumber(value)) {
            throw new IllegalArgumentException("HUD scale must be numeric.");
        }
        try {
            return value.getAsFloat();
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("HUD scale must be numeric.", error);
        }
    }

    private static float readOptionalScale(JsonElement value, float fallback) {
        return isNumber(value) ? readScale(value) : fallback;
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static void loadEnabled(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement enabled = moduleJson.get("enabled");
        if (enabled == null) {
            return;
        }
        if (!enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) {
            logger.warn("Ignoring invalid enabled state for module '{}'.", module.id());
            return;
        }
        try {
            module.setEnabled(enabled.getAsBoolean());
        } catch (IllegalStateException error) {
            logger.warn("Could not apply saved state for module '{}'.", module.id(), error);
        }
    }

    private static void loadSettings(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement settingsElement = moduleJson.get("settings");
        if (settingsElement == null) {
            return;
        }
        if (!settingsElement.isJsonObject()) {
            logger.warn("Ignoring invalid settings object for module '{}'.", module.id());
            return;
        }

        JsonObject settingsJson = settingsElement.getAsJsonObject();
        for (Setting<?> setting : module.settings()) {
            JsonElement value = settingsJson.get(setting.id());
            if (value == null) {
                continue;
            }
            try {
                setting.loadJson(value);
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid value for setting '{}.{}'.", module.id(), setting.id(), error);
            }
        }
    }

    public static void save(Path path, ModuleManager manager) throws IOException {
        save(path, manager, null);
    }

    public static void save(Path path, ModuleManager manager, ClientPreferences preferences) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent == null) {
            throw new IOException("Module configuration path has no parent directory.");
        }
        Files.createDirectories(parent);

        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);
        JsonObject modulesJson = new JsonObject();
        for (Module module : manager.all()) {
            JsonObject moduleJson = new JsonObject();
            moduleJson.addProperty("enabled", module.isEnabled());
            moduleJson.addProperty("favorite", module.isFavorite());
            JsonObject settingsJson = new JsonObject();
            for (Setting<?> setting : module.settings()) {
                settingsJson.add(setting.id(), setting.toJson());
            }
            moduleJson.add("settings", settingsJson);
            if (module instanceof HudModule hudModule) {
                JsonObject hudJson = new JsonObject();
                hudJson.addProperty("x", hudModule.x());
                hudJson.addProperty("y", hudModule.y());
                hudJson.addProperty("scale", hudModule.scale());
                moduleJson.add("hud", hudJson);
            }
            modulesJson.add(module.id(), moduleJson);
        }
        root.add("modules", modulesJson);
        if (preferences != null) {
            root.add("preferences", preferences.toJson());
        }

        Path temporaryPath = parent.resolve(path.getFileName() + ".tmp");
        try {
            Files.writeString(temporaryPath, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(
                        temporaryPath,
                        path.toAbsolutePath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporaryPath, path.toAbsolutePath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }
}
