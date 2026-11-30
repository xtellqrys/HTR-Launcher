package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphics;

public final class IconTexture {
    private static final int WHITE = 0xFFE6EAF0;
    private static final int[][] GEAR_DIRECTIONS = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};

    private IconTexture() {}

    public static void drawModule(GuiGraphics graphics, String id, int centerX, int centerY, int size) {
        int left = centerX - size / 2;
        int top = centerY - size / 2;
        int unit = Math.max(2, size / 12);
        String kind = switch (id) {
            case "fps", "ping" -> "bars";
            case "cps", "key-strokes", "tab-editor", "scoreboard" -> "grid";
            case "coordinates", "view-angles", "direction-hud" -> "compass";
            case "day-counter", "time-changer", "custom-skies" -> "sun";
            case "waypoints" -> "pin";
            case "crosshair", "attack-indicator" -> "target";
            case "potion-effects", "potion-counter", "saturation" -> "flask";
            case "cooldowns" -> "hourglass";
            case "chat", "titles" -> "bubble";
            case "item-counter", "pack-organizer", "shulker-preview" -> "box";
            case "particle-changer", "color-saturation", "hit-color" -> "spark";
            case "toggle-sneak-sprint", "motion-blur", "reach-display" -> "motion";
            case "nametags", "nick-hider", "replay-mod" -> "tag";
            default -> "diamond";
        };
        switch (kind) {
            case "bars" -> {
                bar(graphics, left + unit, top + size - 2 * unit, unit, 3 * unit);
                bar(graphics, left + 4 * unit, top + size - 4 * unit, unit, 5 * unit);
                bar(graphics, left + 7 * unit, top + size - 7 * unit, unit, 8 * unit);
                bar(graphics, left + 10 * unit, top + size - 10 * unit, unit, 11 * unit);
            }
            case "grid", "box" -> {
                for (int row = 0; row < 2; row++) {
                    for (int column = 0; column < 2; column++) {
                        graphics.fill(left + (2 + column * 5) * unit, top + (2 + row * 5) * unit,
                                left + (5 + column * 5) * unit, top + (5 + row * 5) * unit, WHITE);
                    }
                }
                if ("box".equals(kind)) {
                    graphics.fill(left + 2 * unit, top + 8 * unit, left + 10 * unit, top + 9 * unit, WHITE);
                }
            }
            case "compass" -> {
                bar(graphics, centerX - unit / 2, top + 2 * unit, unit, size - 4 * unit);
                bar(graphics, left + 2 * unit, centerY - unit / 2, size - 4 * unit, unit);
                graphics.fill(centerX - unit, centerY - unit, centerX + unit, centerY + unit, WHITE);
            }
            case "sun" -> {
                graphics.fill(centerX - 3 * unit, centerY - 3 * unit, centerX + 3 * unit, centerY + 3 * unit, WHITE);
                bar(graphics, centerX - unit / 2, top + unit, unit, unit * 2);
                bar(graphics, centerX - unit / 2, centerY + 3 * unit, unit, unit * 2);
                bar(graphics, left + unit, centerY - unit / 2, unit * 2, unit);
                bar(graphics, centerX + 3 * unit, centerY - unit / 2, unit * 2, unit);
            }
            case "pin" -> {
                graphics.fill(centerX - 3 * unit, top + unit, centerX + 3 * unit, top + 7 * unit, WHITE);
                graphics.fill(centerX - 2 * unit, top + 6 * unit, centerX + 2 * unit, top + 9 * unit, WHITE);
                graphics.fill(centerX - unit, top + 9 * unit, centerX + unit, top + 11 * unit, WHITE);
                graphics.fill(centerX - unit, top + 3 * unit, centerX + unit, top + 5 * unit, UiTheme.CARD);
            }
            case "target" -> {
                bar(graphics, centerX - unit / 2, top + unit, unit, size - 2 * unit);
                bar(graphics, left + unit, centerY - unit / 2, size - 2 * unit, unit);
                graphics.fill(centerX - unit, centerY - unit, centerX + unit, centerY + unit, WHITE);
            }
            case "flask" -> {
                bar(graphics, centerX - unit, top + unit, 2 * unit, 3 * unit);
                graphics.fill(centerX - 2 * unit, top + 4 * unit, centerX + 2 * unit, top + 5 * unit, WHITE);
                graphics.fill(centerX - 4 * unit, top + 5 * unit, centerX + 4 * unit, top + 10 * unit, WHITE);
                graphics.fill(centerX - 3 * unit, top + 7 * unit, centerX + 3 * unit, top + 9 * unit, UiTheme.CARD);
            }
            case "hourglass" -> {
                bar(graphics, left + 2 * unit, top + unit, size - 4 * unit, unit);
                bar(graphics, left + 2 * unit, top + 10 * unit, size - 4 * unit, unit);
                graphics.fill(left + 3 * unit, top + 2 * unit, left + 9 * unit, top + 3 * unit, WHITE);
                graphics.fill(left + 4 * unit, top + 3 * unit, left + 8 * unit, top + 5 * unit, WHITE);
                graphics.fill(left + 5 * unit, top + 5 * unit, left + 7 * unit, top + 7 * unit, WHITE);
                graphics.fill(left + 4 * unit, top + 7 * unit, left + 8 * unit, top + 9 * unit, WHITE);
            }
            case "bubble" -> {
                graphics.fill(left + unit, top + 2 * unit, left + 11 * unit, top + 8 * unit, WHITE);
                graphics.fill(left + 3 * unit, top + 8 * unit, left + 5 * unit, top + 10 * unit, WHITE);
                graphics.fill(left + 3 * unit, top + 3 * unit, left + 9 * unit, top + 4 * unit, UiTheme.CARD);
                graphics.fill(left + 3 * unit, top + 5 * unit, left + 8 * unit, top + 6 * unit, UiTheme.CARD);
            }
            case "spark" -> {
                bar(graphics, centerX - unit / 2, top + unit, unit, size - 2 * unit);
                bar(graphics, left + unit, centerY - unit / 2, size - 2 * unit, unit);
                graphics.fill(centerX - unit, centerY - unit, centerX + unit, centerY + unit, WHITE);
                graphics.fill(left + 2 * unit, top + 2 * unit, left + 4 * unit, top + 4 * unit, WHITE);
                graphics.fill(left + 8 * unit, top + 8 * unit, left + 10 * unit, top + 10 * unit, WHITE);
            }
            case "motion" -> {
                bar(graphics, left + unit, top + 3 * unit, 4 * unit, unit);
                bar(graphics, left, top + 6 * unit, 5 * unit, unit);
                bar(graphics, left + unit, top + 9 * unit, 4 * unit, unit);
                graphics.fill(left + 7 * unit, top + 2 * unit, left + 10 * unit, top + 5 * unit, WHITE);
                graphics.fill(left + 6 * unit, top + 5 * unit, left + 9 * unit, top + 9 * unit, WHITE);
                graphics.fill(left + 8 * unit, top + 9 * unit, left + 11 * unit, top + 11 * unit, WHITE);
            }
            case "tag" -> {
                graphics.fill(left + unit, top + 3 * unit, left + 9 * unit, top + 9 * unit, WHITE);
                graphics.fill(left + 9 * unit, top + 5 * unit, left + 11 * unit, top + 7 * unit, WHITE);
                graphics.fill(left + 3 * unit, top + 5 * unit, left + 5 * unit, top + 7 * unit, UiTheme.CARD);
            }
            default -> {
                graphics.fill(centerX - unit, top + unit, centerX + unit, top + 2 * unit, WHITE);
                graphics.fill(centerX - 2 * unit, top + 2 * unit, centerX + 2 * unit, top + 3 * unit, WHITE);
                graphics.fill(centerX - 3 * unit, top + 3 * unit, centerX + 3 * unit, top + 9 * unit, WHITE);
                graphics.fill(centerX - 2 * unit, top + 9 * unit, centerX + 2 * unit, top + 10 * unit, WHITE);
                graphics.fill(centerX - unit, top + 10 * unit, centerX + unit, top + 11 * unit, WHITE);
            }
        }
    }

    public static void drawGear(GuiGraphics graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 8);
        graphics.fill(centerX - unit, centerY - unit, centerX + unit + 1, centerY + unit + 1, WHITE);
        for (int[] direction : GEAR_DIRECTIONS) {
            int x = centerX + direction[0] * unit * 2;
            int y = centerY + direction[1] * unit * 2;
            graphics.fill(x - unit / 2, y - unit / 2, x + unit, y + unit, WHITE);
        }
    }

    public static void drawBack(GuiGraphics graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 6);
        graphics.fill(centerX - unit, centerY - unit * 3, centerX, centerY - unit * 2, WHITE);
        graphics.fill(centerX - unit * 2, centerY - unit * 2, centerX - unit, centerY - unit, WHITE);
        graphics.fill(centerX - unit * 3, centerY - unit, centerX - unit * 2, centerY + unit, WHITE);
        graphics.fill(centerX - unit * 2, centerY + unit, centerX - unit, centerY + unit * 2, WHITE);
        graphics.fill(centerX - unit, centerY + unit * 2, centerX, centerY + unit * 3, WHITE);
        graphics.fill(centerX, centerY - unit, centerX + unit * 3, centerY + unit, WHITE);
    }

    public static void drawStar(GuiGraphics graphics, int centerX, int centerY, boolean filled) {
        int color = filled ? 0xFFE6C875 : WHITE;
        for (int offset = 0; offset < 5; offset++) {
            int y = centerY - 5 + offset * 2;
            int halfWidth = offset < 3 ? offset + 1 : 5 - offset;
            graphics.fill(centerX - halfWidth, y, centerX + halfWidth + 1, y + 1, color);
        }
    }

    private static void bar(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, WHITE);
    }
}
