package com.hinaclient.hina.ui.hud;

import io.github.humbleui.skija.Canvas;

public interface HudElement {
    HudPlacement getHudPlacement();

    HudPlacement.Bounds getHudBounds(float viewportWidth, float viewportHeight, boolean preview);

    /** The editor draws into an already GUI-scaled canvas, even when the module is disabled. */
    void renderHudPreview(Canvas canvas, HudPlacement.Bounds bounds);
}
