package com.hinaclient.hina.ui.clickgui.setting;

import com.hinaclient.hina.setting.ColorSetting;
import com.hinaclient.hina.ui.clickgui.ClickGuiStyle;
import com.hinaclient.hina.ui.clickgui.Component;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;

public class ColorComponent extends Component {
    private static final float PAD = ClickGuiStyle.PADDING;
    private static final float PICKER_TOP = 22f;
    private static final float PICKER_GAP = 7f;
    private static final float HUE_HEIGHT = 10f;
    private static final int[] HUE_COLORS = {
            0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
    };
    private static final int[] WHITE_GRADIENT = {0xFFFFFFFF, 0x00FFFFFF};
    private static final int[] BLACK_GRADIENT = {0x00000000, 0xFF000000};

    private final ColorSetting colorSetting;
    private float currentX, currentY;
    private boolean draggingHue, draggingSatVal;
    private float hue, saturation, brightness;

    public ColorComponent(ColorSetting setting, float width, float height) {
        super(setting, width, height);
        this.colorSetting = setting;
        updateHSB();
    }

    private void updateHSB() {
        float[] hsb = RGBtoHSB(colorSetting.getColor());
        hue = hsb[0];
        saturation = hsb[1];
        brightness = hsb[2];
    }

    private void updateColor() {
        colorSetting.setValue(HSBtoRGB(hue, saturation, brightness));
    }

    private float pickerHeight() {
        return height - PICKER_TOP - PICKER_GAP - HUE_HEIGHT - PAD;
    }

    @Override
    public void render(Canvas canvas, float x, float y, int mouseX, int mouseY) {
        if (!setting.isVisible()) return;
        this.currentX = x;
        this.currentY = y;

        if (!draggingHue && !draggingSatVal) updateHSB();

        float contentW = width - PAD * 2f;
        float pickerH = pickerHeight();
        float pickerX = x + PAD, pickerY = y + PICKER_TOP;
        float hueY = pickerY + pickerH + PICKER_GAP;

        if (draggingHue) {
            float diff = Math.clamp((mouseX - pickerX) / contentW, 0f, 1f);
            hue = diff;
            updateColor();
        } else if (draggingSatVal) {
            float diffX = Math.clamp((mouseX - pickerX) / contentW, 0f, 1f);
            float diffY = Math.clamp((mouseY - pickerY) / pickerH, 0f, 1f);
            saturation = diffX;
            brightness = 1f - diffY;
            updateColor();
        }

        ClickGuiStyle.drawSettingBackground(canvas, x, y, width, height, ClickGuiStyle.SETTING_BG);
        ClickGuiStyle.drawSettingText(canvas, setting.getName(), pickerX, y + 11f,
                contentW - 20f, ClickGuiStyle.TEXT_SECONDARY);
        RRect picker = RRect.makeXYWH(pickerX, pickerY, contentW, pickerH, 4f);
        RRect hueBar = RRect.makeXYWH(pickerX, hueY, contentW, HUE_HEIGHT, HUE_HEIGHT / 2f);
        try (Paint paint = new Paint();
             Shader white = Shader.makeLinearGradient(pickerX, pickerY, pickerX + contentW, pickerY, WHITE_GRADIENT);
             Shader black = Shader.makeLinearGradient(pickerX, pickerY, pickerX, pickerY + pickerH, BLACK_GRADIENT);
             Shader spectrum = Shader.makeLinearGradient(pickerX, hueY, pickerX + contentW, hueY, HUE_COLORS)) {
            canvas.drawRRect(RRect.makeXYWH(pickerX + contentW - 14f, y + 6f, 14f, 10f, 3f),
                    paint.setColor(colorSetting.getColor()));
            canvas.drawRRect(picker, paint.setColor(HSBtoRGB(hue, 1f, 1f)));
            canvas.drawRRect(picker, paint.setShader(white));
            canvas.drawRRect(picker, paint.setShader(black));
            canvas.drawRRect(hueBar, paint.setShader(spectrum));
            paint.setShader(null).setMode(PaintMode.STROKE);
            drawMarker(canvas, paint, pickerX + saturation * contentW, pickerY + (1f - brightness) * pickerH);
            drawMarker(canvas, paint, pickerX + hue * contentW, hueY + HUE_HEIGHT / 2f);
        }
    }

    private static void drawMarker(Canvas canvas, Paint paint, float x, float y) {
        canvas.drawCircle(x, y, 4f, paint.setColor(0x99000000).setStrokeWidth(3f));
        canvas.drawCircle(x, y, 4f, paint.setColor(ClickGuiStyle.KNOB).setStrokeWidth(1.5f));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!setting.isVisible()) return false;
        float contentW = width - PAD * 2f, pickerH = pickerHeight();
        float pickerX = currentX + PAD, pickerY = currentY + PICKER_TOP;
        float hueY = pickerY + pickerH + PICKER_GAP;
        if (button == 0) {
            if (isHovered(mx, my, pickerX, pickerY, contentW, pickerH)) {
                draggingSatVal = true;
                return true;
            }
            if (isHovered(mx, my, pickerX, hueY, contentW, HUE_HEIGHT)) {
                draggingHue = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0) {
            draggingHue = false;
            draggingSatVal = false;
        }
        return false;
    }

    private static float[] RGBtoHSB(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        float rf = r / 255f, gf = g / 255f, bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float delta = max - min;
        float hue = 0f;
        if (delta != 0) {
            if (max == rf) hue = ((gf - bf) / delta) % 6f;
            else if (max == gf) hue = ((bf - rf) / delta) + 2f;
            else hue = ((rf - gf) / delta) + 4f;
            hue /= 6f;
            if (hue < 0) hue += 1f;
        }
        float saturation = (max == 0) ? 0 : delta / max;
        float brightness = max;
        return new float[]{hue, saturation, brightness};
    }

    private static int HSBtoRGB(float hue, float saturation, float brightness) {
        float h = (hue - (float) Math.floor(hue)) * 6f;
        int i = (int) h;
        float f = h - i;
        float p = brightness * (1f - saturation);
        float q = brightness * (1f - saturation * f);
        float t = brightness * (1f - saturation * (1f - f));
        float r, g, b;
        switch (i) {
            case 0: r = brightness; g = t; b = p; break;
            case 1: r = q; g = brightness; b = p; break;
            case 2: r = p; g = brightness; b = t; break;
            case 3: r = p; g = q; b = brightness; break;
            case 4: r = t; g = p; b = brightness; break;
            case 5: r = brightness; g = p; b = q; break;
            default: r = g = b = 0; break;
        }
        return 0xFF000000 | ((int)(r * 255) << 16) | ((int)(g * 255) << 8) | (int)(b * 255);
    }
}
