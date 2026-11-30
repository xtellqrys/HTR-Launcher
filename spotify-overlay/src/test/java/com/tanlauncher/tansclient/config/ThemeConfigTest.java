package com.tanlauncher.tansclient.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThemeConfigTest {
    @TempDir
    Path tempDirectory;

    @Test
    void loadsLauncherPaletteAndRadius() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "#76D8BA",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "cornerRadius": 14,
                  "gradientStart": "#10191A",
                  "gradientEnd": "#202F30",
                  "fontFamily": "minecraft:uniform",
                  "blurEnabled": false
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(0xFF76D8BA, theme.primaryColor());
        assertEquals(0xFF92E7CE, theme.accentColor());
        assertEquals(0xFF10191A, theme.backgroundColor());
        assertEquals(14, theme.cornerRadius());
        assertEquals(0xFF10191A, theme.gradientStartColor());
        assertEquals(0xFF202F30, theme.gradientEndColor());
        assertEquals("minecraft:uniform", theme.fontFamily());
        assertEquals(false, theme.blurEnabled());
    }

    @Test
    void fallsBackForInvalidColorAndRadius() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "not-a-color",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "cornerRadius": 50
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(0xFFB69CFF, theme.primaryColor());
        assertEquals(12, theme.cornerRadius());
    }

    @Test
    void suppliesGradientDefaultsForExistingThemeFiles() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "#76D8BA",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "cornerRadius": 12
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(0xFF10191A, theme.gradientStartColor());
        assertEquals("minecraft:default", theme.fontFamily());
        assertEquals(true, theme.blurEnabled());
    }

    @Test
    void savesAndReloadsEditableThemeOverrides() throws Exception {
        Path themeFile = tempDirectory.resolve("config/tansclient/theme-override.json");
        ThemeConfig expected = new ThemeConfig(0xFF123456, 0xFFABCDEF, 0xFF090A0B, 18);

        expected.save(themeFile);

        ThemeConfig actual = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));
        assertEquals(expected, actual);
    }
}
