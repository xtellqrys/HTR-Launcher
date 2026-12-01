package com.tanlauncher.tansclient.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiFontResourceTest {
    @Test
    void interDefinitionUsesPackagedFontAndVanillaFallback() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter.json")) {
            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");

            assertEquals("tansclient:inter/InterVariable.ttf",
                    providers.get(0).getAsJsonObject().get("file").getAsString());
            assertEquals("minecraft:default",
                    providers.get(1).getAsJsonObject().get("id").getAsString());
        }
    }

    @Test
    void packagedInterContainsCommonLauncherGlyphs() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter/InterVariable.ttf")) {
            assertTrue(stream != null, "Inter font must be packaged as a classpath resource");
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            assertEquals(-1, font.canDisplayUpTo("HTR Launcher 0123456789 AaZz?!-"));
        }
    }
}
