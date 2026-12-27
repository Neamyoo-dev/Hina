package com.hinaclient.hina.ui.clickgui;

import com.hinaclient.hina.skia.font.FontManager;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontMetrics;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

public final class ClickGuiStyle {
    public static final int TEXT_PRIMARY = 0xFFF5F6FA;
    public static final int TEXT_SECONDARY = 0xFFCDD1DC;
    public static final int TEXT_MUTED = 0xFF9BA2B2;
    public static final int SETTING_BG = 0x80202530;
    public static final int SETTING_HOVER = 0xA62B303C;
    public static final int SETTING_ACTIVE = 0xCC343B4B;
    public static final int BORDER = 0x1FFFFFFF;
    public static final int RECESSED = 0x66080A10;
    public static final int TRACK = 0x40CAD0DA;
    public static final int KNOB = 0xFFF9FAFC;
    public static final float PADDING = 8f;

    private ClickGuiStyle() {}

    public static void drawFittedText(Canvas canvas, String text, float x, float baseline, float width,
                                      Font font, Paint paint) {
        if (width <= 0 || text.isEmpty()) return;
        Rect bounds = font.measureText(text, paint);
        if (bounds.getRight() <= width) {
            canvas.drawString(text, x, baseline, font, paint);
            return;
        }
        canvas.save();
        try {
            canvas.clipRect(Rect.makeXYWH(x, baseline + bounds.getTop() - 1f, width, bounds.getHeight() + 2f));
            canvas.drawString(text, x, baseline, font, paint);
        } finally {
            canvas.restore();
        }
    }

    public static void drawSettingBackground(Canvas canvas, float x, float y, float width, float height, int color) {
        RRect bounds = RRect.makeXYWH(x + 0.5f, y + 0.5f, width - 1f, height - 1f, 5f);
        try (Paint paint = new Paint().setColor(color)) {
            canvas.drawRRect(bounds, paint);
            paint.setColor(BORDER).setMode(PaintMode.STROKE).setStrokeWidth(1f);
            canvas.drawRRect(bounds, paint);
        }
    }

    public static void drawSettingText(Canvas canvas, String text, float x, float centerY, float width, int color) {
        Font font = FontManager.INSTANCE.getTextFont(10f);
        FontMetrics metrics = font.getMetrics();
        float baseline = centerY - (metrics.getAscent() + metrics.getDescent()) / 2f;
        try (Paint paint = new Paint().setColor(color)) {
            drawFittedText(canvas, text, x, baseline, width, font, paint);
        }
    }

    public static void drawSettingPair(Canvas canvas, String label, String value, float x, float centerY,
                                       float width, int labelColor, int valueColor) {
        Font font = FontManager.INSTANCE.getTextFont(10f);
        FontMetrics metrics = font.getMetrics();
        float baseline = centerY - (metrics.getAscent() + metrics.getDescent()) / 2f;
        float valueWidth = Math.min(width / 2f, font.measureTextWidth(value));
        float valueX = x + width - valueWidth;
        try (Paint paint = new Paint().setColor(labelColor)) {
            drawFittedText(canvas, label, x, baseline, width - valueWidth - 6f, font, paint);
            drawFittedText(canvas, value, valueX, baseline, valueWidth, font, paint.setColor(valueColor));
        }
    }
}
