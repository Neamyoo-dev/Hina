package com.hinaclient.hina.ui.clickgui;

import io.github.humbleui.types.Rect;

import static com.hinaclient.hina.ui.clickgui.ClickGuiMetrics.*;

/** Geometry in the panel's logical coordinates, shared by drawing and input. */
record ClickGuiLayout(float scale, float left, float top, float maxColumnHeight,
                      Rect search, Rect hudAction, Rect closeAction) {
    static ClickGuiLayout calculate(float screenWidth, float screenHeight, int columns, float uiScale) {
        float groupWidth = columns * COLUMN_WIDTH + (columns - 1) * COLUMN_GAP;
        float fit = Math.min(1f, Math.min(screenWidth / (groupWidth + 125f), screenHeight / 260f));
        float scale = fit * uiScale;
        float width = screenWidth / scale;
        float height = screenHeight / scale;
        float left = (width - groupWidth) / 2f;
        float top = Math.clamp(height * 0.045f, 13f, 26f);
        float right = left + groupWidth;
        Rect close = Rect.makeXYWH(right - TOOLBAR_HEIGHT, top, TOOLBAR_HEIGHT, TOOLBAR_HEIGHT);
        Rect hud = Rect.makeXYWH(close.getLeft() - TOOLBAR_HEIGHT - 5f, top, TOOLBAR_HEIGHT, TOOLBAR_HEIGHT);
        float searchWidth = Math.min(204f, hud.getLeft() - left - 8f);
        Rect search = Rect.makeXYWH(hud.getLeft() - searchWidth - 8f, top, searchWidth, TOOLBAR_HEIGHT);
        float columnTop = top + TOOLBAR_HEIGHT + 14f;
        return new ClickGuiLayout(scale, left, columnTop, height - columnTop - 27f, search, hud, close);
    }

    float columnX(int index) {
        return left + index * (COLUMN_WIDTH + COLUMN_GAP);
    }
}
