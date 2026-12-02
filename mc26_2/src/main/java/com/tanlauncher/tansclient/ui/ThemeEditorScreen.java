package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ThemeConfig;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ThemeEditorScreen extends Screen {
    private static final Pattern HEX_COLOR = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final int SV_STEPS = 48;
    private static final Identifier HUE_WHEEL = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/hue-wheel.png");

    private final Screen parent;
    private final List<Button> presetButtons = new ArrayList<>();
    private EditBox primaryField;
    private EditBox accentField;
    private EditBox backgroundField;
    private Button radiusLabel;
    private int[] saturationColors = new int[SV_STEPS];
    private int radius;
    private float hue;
    private float saturation;
    private float brightness;
    private String resetPresetId = "purple";
    private String status = "";
    private int contentLeft;
    private int contentWidth;
    private int pickerLeft;
    private int pickerTop;
    private int pickerWidth;
    private int pickerHeight;
    private int wheelLeft;
    private int wheelTop;
    private int wheelSize;
    private boolean dirty;
    private DragTarget dragTarget = DragTarget.NONE;

    public ThemeEditorScreen(Screen parent) {
        super(UiTheme.text("HTR Client theme"));
        this.parent = parent;
        ThemeConfig theme = TansClient.currentTheme();
        radius = theme.cornerRadius();
        resetPresetId = ThemeRegistry.CUSTOM_ID.equals(theme.presetId()) ? "purple" : theme.presetId();
        setPickerColor(theme.accentColor());
    }

    @Override
    protected void init() {
        contentWidth = Math.min(520, this.width - 32);
        contentLeft = (this.width - contentWidth) / 2;
        int presetGap = 4;
        int presetWidth = (contentWidth - 32 - presetGap * 5) / 6;
        for (int index = 0; index < ThemeRegistry.presets().size() + 1; index++) {
            String id = index == ThemeRegistry.presets().size()
                    ? ThemeRegistry.CUSTOM_ID
                    : ThemeRegistry.presets().get(index).id();
            Button button = Button.builder(UiTheme.text(""), ignored -> selectPreset(id))
                    .bounds(contentLeft + 16 + index * (presetWidth + presetGap), 100,
                            presetWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                    .build();
            presetButtons.add(addRenderableWidget(button));
        }
        updatePresetButtons();
        addRenderableWidget(Button.builder(UiTheme.text("Background"), button ->
                        MinecraftScreenAdapter.setScreen(
                                Minecraft.getInstance(), new BackgroundEditorScreen(this)))
                .bounds(contentLeft + contentWidth - 102, 52, 102, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());

        wheelLeft = contentLeft + 20;
        wheelTop = 142;
        wheelSize = Math.min(132, Math.max(88, contentWidth - 360));
        pickerWidth = Math.round(wheelSize * 0.55F);
        pickerHeight = pickerWidth;
        pickerLeft = wheelLeft + (wheelSize - pickerWidth) / 2;
        pickerTop = wheelTop + (wheelSize - pickerHeight) / 2;

        int fieldLeft = contentLeft + contentWidth - 180;
        primaryField = createColorField(fieldLeft, 146, TansClient.currentTheme().primaryColor());
        accentField = createColorField(fieldLeft, 178, TansClient.currentTheme().accentColor());
        backgroundField = createColorField(fieldLeft, 210, TansClient.currentTheme().backgroundColor());
        addRenderableWidget(primaryField);
        addRenderableWidget(accentField);
        addRenderableWidget(backgroundField);

        addRenderableWidget(Button.builder(UiTheme.text("−"), button -> {
                    radius = Math.max(2, radius - 1);
                    radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
                    previewFromFields();
                })
                .bounds(fieldLeft, 258, 34, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        radiusLabel = Button.builder(UiTheme.text("Radius: " + radius), button -> {})
                .bounds(fieldLeft + 40, 258, 100, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        radiusLabel.active = false;
        addRenderableWidget(radiusLabel);
        addRenderableWidget(Button.builder(UiTheme.text("+"), button -> {
                    radius = Math.min(20, radius + 1);
                    radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
                    previewFromFields();
                })
                .bounds(fieldLeft + 146, 258, 34, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());

        addRenderableWidget(Button.builder(UiTheme.text("Reset to preset"), button -> resetToPreset())
                .bounds(contentLeft, this.height - 44, 142, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Use launcher theme"), button -> resetToLauncherTheme())
                .bounds(contentLeft + 150, this.height - 44, 150, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Apply"), button -> persistPreview())
                .bounds(contentLeft + contentWidth - 166, this.height - 44,
                        76, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(contentLeft + contentWidth - 82, this.height - 44,
                        82, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        rebuildSaturationColors();
    }

    private EditBox createColorField(int x, int y, int color) {
        EditBox field = new EditBox(this.font, x, y, 160, 22, UiTheme.text("Hex color"));
        field.setMaxLength(7);
        field.setValue(formatColor(color));
        field.setHint(UiTheme.text("#RRGGBB"));
        return field;
    }

    private void selectPreset(String id) {
        ThemeConfig theme = TansClient.currentTheme().withPreset(id);
        if (!ThemeRegistry.CUSTOM_ID.equals(id)) {
            resetPresetId = id;
        }
        radius = theme.cornerRadius();
        syncFields(theme);
        persistTheme(theme);
    }

    private void resetToPreset() {
        ThemeConfig theme = TansClient.currentTheme().withPreset(resetPresetId);
        radius = theme.cornerRadius();
        syncFields(theme);
        persistTheme(theme);
    }

    private void resetToLauncherTheme() {
        try {
            TansClient.resetThemeOverride();
            ThemeConfig theme = TansClient.currentTheme();
            radius = theme.cornerRadius();
            resetPresetId = ThemeRegistry.CUSTOM_ID.equals(theme.presetId()) ? "purple" : theme.presetId();
            syncFields(theme);
            dirty = false;
            status = "Restored the theme supplied by HTR Launcher.";
            updatePresetButtons();
        } catch (IOException error) {
            status = "Could not restore launcher theme: " + error.getMessage();
        }
    }

    private void previewFromFields() {
        Integer primary = parseColor(primaryField.getValue());
        Integer accent = parseColor(accentField.getValue());
        Integer background = parseColor(backgroundField.getValue());
        if (primary == null || accent == null || background == null) {
            return;
        }
        ThemeConfig current = TansClient.currentTheme();
        ThemeConfig next;
        if (primary == current.primaryColor()
                && accent == current.accentColor()
                && background == current.backgroundColor()) {
            next = current.withCornerRadius(radius);
        } else {
            next = current.withCustomColors(primary, accent, background, radius);
        }
        if (!next.equals(current)) {
            TansClient.previewThemeOverride(next);
            dirty = true;
            status = "Custom theme preview.";
            updatePresetButtons();
            setPickerColor(accent);
        }
    }

    private void previewPickerColor() {
        int color = ThemeRegistry.hsvToColor(hue, saturation, brightness);
        accentField.setValue(formatColor(color));
        previewFromFields();
    }

    private void persistPreview() {
        previewFromFields();
        persistTheme(TansClient.currentTheme());
    }

    private void persistTheme(ThemeConfig theme) {
        try {
            TansClient.saveThemeOverride(theme);
            dirty = false;
            status = "Theme applied and saved.";
            updatePresetButtons();
        } catch (IOException error) {
            status = "Could not save theme: " + error.getMessage();
        }
    }

    private boolean persistIfDirty() {
        if (!dirty) {
            return true;
        }
        try {
            TansClient.saveThemeOverride(TansClient.currentTheme());
            dirty = false;
            return true;
        } catch (IOException error) {
            status = "Could not save theme: " + error.getMessage();
            return false;
        }
    }

    private void syncFields(ThemeConfig theme) {
        primaryField.setValue(formatColor(theme.primaryColor()));
        accentField.setValue(formatColor(theme.accentColor()));
        backgroundField.setValue(formatColor(theme.backgroundColor()));
        radius = theme.cornerRadius();
        radiusLabel.setMessage(UiTheme.text("Radius: " + radius));
        setPickerColor(theme.accentColor());
        updatePresetButtons();
    }

    private void updatePresetButtons() {
        if (presetButtons.isEmpty()) {
            return;
        }
        String selected = TansClient.currentTheme().presetId();
        for (int index = 0; index < presetButtons.size(); index++) {
            String id = index == ThemeRegistry.presets().size()
                    ? ThemeRegistry.CUSTOM_ID
                    : ThemeRegistry.presets().get(index).id();
            String label = id.equals(ThemeRegistry.CUSTOM_ID)
                    ? "Custom"
                    : ThemeRegistry.preset(id).label();
            presetButtons.get(index).setMessage(UiTheme.text(
                    id.equals(selected) ? "[" + label.toUpperCase(Locale.ROOT) + "]" : label.toUpperCase(Locale.ROOT)));
        }
    }

    private void setPickerColor(int color) {
        float red = ((color >> 16) & 0xFF) / 255.0F;
        float green = ((color >> 8) & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float delta = max - min;
        if (delta == 0) {
            hue = 0;
        } else if (max == red) {
            hue = 60.0F * (((green - blue) / delta) % 6.0F);
        } else if (max == green) {
            hue = 60.0F * ((blue - red) / delta + 2.0F);
        } else {
            hue = 60.0F * ((red - green) / delta + 4.0F);
        }
        if (hue < 0) {
            hue += 360.0F;
        }
        saturation = max == 0 ? 0 : delta / max;
        brightness = max;
        rebuildSaturationColors();
    }

    private void rebuildSaturationColors() {
        for (int index = 0; index < SV_STEPS; index++) {
            float value = index / (float) (SV_STEPS - 1);
            saturationColors[index] = ThemeRegistry.hsvToColor(hue, value, 1.0F);
        }
    }

    private void updatePickerFromPointer(double mouseX, double mouseY, DragTarget target) {
        if (target == DragTarget.HUE) {
            double centerX = wheelLeft + wheelSize / 2.0;
            double centerY = wheelTop + wheelSize / 2.0;
            double angle = Math.toDegrees(Math.atan2(mouseY - centerY, mouseX - centerX)) + 90.0;
            hue = (float) ((angle % 360.0 + 360.0) % 360.0);
            rebuildSaturationColors();
        } else {
            saturation = (float) clamp((mouseX - pickerLeft) / pickerWidth, 0.0, 1.0);
            brightness = 1.0F - (float) clamp((mouseY - pickerTop) / pickerHeight, 0.0, 1.0);
        }
        previewPickerColor();
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private boolean isInHueRing(double mouseX, double mouseY) {
        double centerX = wheelLeft + wheelSize / 2.0;
        double centerY = wheelTop + wheelSize / 2.0;
        double normalizedDistance = Math.hypot(mouseX - centerX, mouseY - centerY) / (wheelSize / 2.0);
        return normalizedDistance >= 0.75 && normalizedDistance <= 0.98;
    }

    private static Integer parseColor(String value) {
        Matcher matcher = HEX_COLOR.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        return 0xFF000000 | Integer.parseInt(matcher.group(1), 16);
    }

    private static String formatColor(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0x00FFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() == 0 && mouseX >= pickerLeft && mouseX < pickerLeft + pickerWidth
                && mouseY >= pickerTop && mouseY < pickerTop + pickerHeight) {
            dragTarget = DragTarget.SATURATION_BRIGHTNESS;
            updatePickerFromPointer(mouseX, mouseY, dragTarget);
            return true;
        }
        if (event.button() == 0 && isInHueRing(mouseX, mouseY)) {
            dragTarget = DragTarget.HUE;
            updatePickerFromPointer(mouseX, mouseY, dragTarget);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragTarget != DragTarget.NONE) {
            updatePickerFromPointer(event.x(), event.y(), dragTarget);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragTarget != DragTarget.NONE) {
            dragTarget = DragTarget.NONE;
            persistPreview();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        previewFromFields();
        graphics.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);
        UiShape.rounded(graphics, contentLeft - 12, 38, contentLeft + contentWidth + 12,
                this.height - 30, UiTheme.BORDER, UiTheme.RADIUS_LARGE);
        UiShape.rounded(graphics, contentLeft - 11, 39, contentLeft + contentWidth + 11,
                this.height - 31, UiTheme.PANEL, Math.max(2, UiTheme.RADIUS_LARGE - 1));
        graphics.text(this.font, UiTheme.text("HTR Client theme"), contentLeft, 58, UiTheme.TEXT);
        graphics.text(this.font, UiTheme.text("Choose a preset or customize the accent and palette."),
                contentLeft, 78, UiTheme.TEXT_SECONDARY);

        graphics.text(this.font, UiTheme.text("HUE PALETTE"), wheelLeft, wheelTop - 12, UiTheme.TEXT_MUTED);
        graphics.blit(RenderPipelines.GUI_TEXTURED, HUE_WHEEL,
                wheelLeft, wheelTop, wheelSize, wheelSize,
                0, 0, 128, 128, 128, 128);
        double hueAngle = Math.toRadians(hue - 90.0F);
        double hueMarkerRadius = wheelSize * 0.435;
        int hueMarkerX = wheelLeft + wheelSize / 2
                + (int) Math.round(Math.cos(hueAngle) * hueMarkerRadius);
        int hueMarkerY = wheelTop + wheelSize / 2
                + (int) Math.round(Math.sin(hueAngle) * hueMarkerRadius);
        graphics.fill(hueMarkerX - 3, hueMarkerY - 3, hueMarkerX + 4, hueMarkerY + 4, UiTheme.BORDER);
        graphics.fill(hueMarkerX - 2, hueMarkerY - 2, hueMarkerX + 3, hueMarkerY + 3, UiTheme.TEXT);
        graphics.text(this.font, UiTheme.text("SATURATION / BRIGHTNESS"),
                pickerLeft, pickerTop - 12, UiTheme.TEXT_MUTED);
        for (int index = 0; index < SV_STEPS; index++) {
            int left = pickerLeft + pickerWidth * index / SV_STEPS;
            int right = pickerLeft + pickerWidth * (index + 1) / SV_STEPS;
            graphics.fillGradient(left, pickerTop, right, pickerTop + pickerHeight,
                    saturationColors[index], 0xFF000000);
        }
        int markerX = pickerLeft + Math.round(saturation * pickerWidth);
        int markerY = pickerTop + Math.round((1.0F - brightness) * pickerHeight);
        graphics.fill(markerX - 3, markerY - 3, markerX + 4, markerY + 4, UiTheme.BORDER);
        graphics.fill(markerX - 2, markerY - 2, markerX + 3, markerY + 3, UiTheme.TEXT);

        drawColorRow(graphics, "Primary", primaryField, 146);
        drawColorRow(graphics, "Accent", accentField, 178);
        drawColorRow(graphics, "Background", backgroundField, 210);
        graphics.text(this.font, UiTheme.text("Corner radius"), contentLeft + contentWidth - 180,
                265, UiTheme.TEXT_SECONDARY);
        graphics.text(this.font, UiTheme.text("Applied globally; HUD profile layouts are unchanged."),
                contentLeft, 320, UiTheme.TEXT_MUTED);
        if (!status.isBlank()) {
            graphics.text(this.font, UiTheme.text(status), contentLeft, this.height - 62,
                    status.startsWith("Could not") ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawColorRow(GuiGraphicsExtractor graphics, String label, EditBox field, int y) {
        graphics.text(this.font, UiTheme.text(label), contentLeft + contentWidth - 180, y,
                UiTheme.TEXT_SECONDARY);
        Integer color = parseColor(field.getValue());
        UiShape.rounded(graphics, contentLeft + contentWidth - 206, y - 2,
                contentLeft + contentWidth - 186, y + 18,
                color == null ? UiTheme.CARD : color, UiTheme.RADIUS_SMALL);
    }

    @Override
    public void onClose() {
        if (!persistIfDirty()) {
            return;
        }
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private enum DragTarget {
        NONE,
        HUE,
        SATURATION_BRIGHTNESS
    }
}
