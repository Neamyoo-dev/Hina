package com.hinaclient.hina.ui.clickgui.setting;

import com.hinaclient.hina.setting.NumberSetting;
import com.hinaclient.hina.ui.Colors;
import com.hinaclient.hina.ui.clickgui.ClickGuiStyle;
import com.hinaclient.hina.ui.clickgui.Component;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;

public class SliderComponent extends Component {
    private final NumberSetting numSetting;
    private float currentX, currentY;
    private boolean dragging;
    private double displayedValue;
    private String valueText;

    private static final float PAD = ClickGuiStyle.PADDING;
    private static final float SLIDER_H = 3f;
    private static final float KNOB_R = 3.5f;

    public SliderComponent(NumberSetting setting, float width, float height) {
        super(setting, width, height);
        this.numSetting = setting;
    }

    @Override
    public void render(Canvas canvas, float x, float y, int mouseX, int mouseY) {
        if (!setting.isVisible()) return;
        this.currentX = x;
        this.currentY = y;

        if (dragging) updateValue(mouseX);

        ClickGuiStyle.drawSettingBackground(canvas, x, y, width, height, ClickGuiStyle.SETTING_BG);
        double value = numSetting.getValue();
        if (valueText == null || value != displayedValue) {
            displayedValue = value;
            valueText = String.format(numSetting.getIncrement() < 0.1 ? "%.2f" : "%.1f", value);
        }
        ClickGuiStyle.drawSettingPair(canvas, setting.getName(), valueText, x + PAD, y + height / 2 - 4f,
                width - PAD * 2, ClickGuiStyle.TEXT_SECONDARY, ClickGuiStyle.TEXT_PRIMARY);

        float sliderX = x + PAD;
        float sliderY = y + height - 7f;
        float sliderW = width - PAD * 2;
        double range = numSetting.getMax() - numSetting.getMin();
        float fillW = range > 0 ? (float) (sliderW * Math.clamp((value - numSetting.getMin()) / range, 0, 1)) : 0f;
        try (Paint paint = new Paint().setColor(ClickGuiStyle.TRACK)) {
            canvas.drawRRect(RRect.makeXYWH(sliderX, sliderY, sliderW, SLIDER_H, SLIDER_H / 2), paint);
            if (fillW > 0) {
                canvas.drawRRect(RRect.makeXYWH(sliderX, sliderY, fillW, SLIDER_H, SLIDER_H / 2),
                        paint.setColor(Colors.getThemeColor()));
            }
            canvas.drawCircle(sliderX + fillW, sliderY + SLIDER_H / 2, KNOB_R, paint.setColor(ClickGuiStyle.KNOB));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!setting.isVisible()) return false;
        if (isHovered(mouseX, mouseY, currentX, currentY) && button == 0) {
            dragging = true;
            updateValue(mouseX);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) dragging = false;
        return false;
    }

    private void updateValue(double mouseX) {
        double percent = Math.clamp((mouseX - (currentX + PAD)) / (width - PAD * 2), 0, 1);
        double min = numSetting.getMin(), max = numSetting.getMax(), step = numSetting.getIncrement();
        double value = min + (max - min) * percent;
        if (step > 0) value = min + Math.round((value - min) / step) * step;
        numSetting.setValue(Math.clamp(value, min, max));
    }
}
