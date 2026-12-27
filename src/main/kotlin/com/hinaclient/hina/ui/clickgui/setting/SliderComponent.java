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

        if (dragging) {
            float percent = (mouseX - (x + PAD)) / (width - PAD * 2);
            percent = Math.clamp(percent, 0, 1);
            double val = numSetting.getMin() + (numSetting.getMax() - numSetting.getMin()) * percent;
            if (numSetting.getIncrement() > 0)
                val = Math.round(val / numSetting.getIncrement()) * numSetting.getIncrement();
            numSetting.setValue(val);
        }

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
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) dragging = false;
        return false;
    }
}
