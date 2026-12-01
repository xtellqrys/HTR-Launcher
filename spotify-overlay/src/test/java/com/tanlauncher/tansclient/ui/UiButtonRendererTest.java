package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class UiButtonRendererTest {
    @Test
    void buttonStateColorsAreOpaque() {
        int translucentBase = 0x80506070;

        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, false, false) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, true, false) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, true, true) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, false, false, false) >>> 24);
    }

    @Test
    void neutralButtonsUseOneOpaqueColorPerDistinctState() {
        int normal = UiButtonRenderer.neutralStateColor(true, false, false);
        int hovered = UiButtonRenderer.neutralStateColor(true, true, false);
        int pressed = UiButtonRenderer.neutralStateColor(true, true, true);
        int disabled = UiButtonRenderer.neutralStateColor(false, false, false);

        assertEquals(0xFF, normal >>> 24);
        assertNotEquals(normal, hovered);
        assertNotEquals(normal, pressed);
        assertNotEquals(normal, disabled);
    }
}
