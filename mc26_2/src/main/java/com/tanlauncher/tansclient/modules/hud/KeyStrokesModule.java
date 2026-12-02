package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.ClientInputState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class KeyStrokesModule extends HudModule {
    private static final int GAP = 3;
    private final NumberSetting keySize = addSetting(
            new NumberSetting("key-size", "Key size", "", 20, 12, 32, 2)
    );
    private final ColorSetting pressedColor = addSetting(
            new ColorSetting("pressed-color", "Pressed color", "", UiTheme.ACCENT)
    );
    private final ColorSetting unpressedColor = addSetting(
            new ColorSetting("unpressed-color", "Unpressed color", "", 0xBB1A1D24)
    );
    private final NumberSetting fadeTime = addSetting(
            new NumberSetting("fade-time", "Fade time (ms)", "", 150, 0, 1_000, 50)
    );
    private final BooleanSetting showCps = addSetting(
            new BooleanSetting("show-cps", "Show CPS inside mouse keys", "", false)
    );
    private final BooleanSetting showShift = addSetting(
            new BooleanSetting("show-shift", "Show Shift", "", false)
    );
    private final BooleanSetting showCtrl = addSetting(
            new BooleanSetting("show-ctrl", "Show Ctrl", "", false)
    );
    private final ClientInputState input;
    private String leftMouseLabel = "LMB";
    private String rightMouseLabel = "RMB";
    private long nextMouseLabelUpdate;

    public KeyStrokesModule(ClientInputState input) {
        super("key-strokes", "Key Strokes", "Shows movement keys and mouse buttons.", false);
        this.input = input;
    }

    @Override
    protected int contentWidth(Minecraft client) {
        int size = keySize();
        return size * 3 + GAP * 2;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return keySize() * (showShift.value() || showCtrl.value() ? 5 : 4) + GAP * (showShift.value() || showCtrl.value() ? 4 : 3);
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        int size = keySize();
        int width = contentWidth(client);
        long now = System.currentTimeMillis();
        updateMouseLabels(now);
        drawKey(client, graphics, "W", ClientInputState.Input.W, size + GAP, 0, size, size, now);
        drawKey(client, graphics, "A", ClientInputState.Input.A, 0, size + GAP, size, size, now);
        drawKey(client, graphics, "S", ClientInputState.Input.S, size + GAP, size + GAP, size, size, now);
        drawKey(client, graphics, "D", ClientInputState.Input.D, (size + GAP) * 2, size + GAP, size, size, now);
        drawKey(client, graphics, "SPACE", ClientInputState.Input.SPACE, 0, (size + GAP) * 2, width, size, now);
        int mouseWidth = (width - GAP) / 2;
        drawKey(client, graphics, leftMouseLabel, ClientInputState.Input.LEFT_MOUSE, 0,
                (size + GAP) * 3, mouseWidth, size, now);
        drawKey(client, graphics, rightMouseLabel, ClientInputState.Input.RIGHT_MOUSE, mouseWidth + GAP,
                (size + GAP) * 3, mouseWidth, size, now);
        if (showShift.value()) {
            drawKey(client, graphics, "SHIFT", ClientInputState.Input.SHIFT, 0,
                    (size + GAP) * 4, mouseWidth, size, now);
        }
        if (showCtrl.value()) {
            drawKey(client, graphics, "CTRL", ClientInputState.Input.CTRL, mouseWidth + GAP,
                    (size + GAP) * 4, mouseWidth, size, now);
        }
    }

    private void drawKey(
            Minecraft client,
            GuiGraphicsExtractor graphics,
            String label,
            ClientInputState.Input key,
            int x,
            int y,
            int width,
            int height,
            long now
    ) {
        boolean pressed = input.isDown(key);
        long elapsed = now - input.lastPressedAt(key);
        float fade = pressed ? 1.0f : fadeTime.value() <= 0
                ? 0.0f
                : Math.max(0.0f, 1.0f - elapsed / fadeTime.value().floatValue());
        int fill = styledColor(HudDrawing.blend(unpressedColor.value(), pressedColor.value(), fade));
        graphics.fill(x, y, x + width, y + height, fill);
        graphics.fill(x, y, x + width, y + 1, styledColor(0x665F6470));
        HudDrawing.drawCenteredText(
                this,
                client,
                graphics,
                label,
                x + width / 2,
                y + (height - client.font.lineHeight) / 2,
                0xFFF0F0F2
        );
    }

    private void updateMouseLabels(long now) {
        if (now < nextMouseLabelUpdate) {
            return;
        }
        leftMouseLabel = showCps.value() ? "L " + input.leftCps() : "LMB";
        rightMouseLabel = showCps.value() ? "R " + input.rightCps() : "RMB";
        nextMouseLabelUpdate = now + 100;
    }

    private int keySize() {
        return keySize.value().intValue();
    }
}
