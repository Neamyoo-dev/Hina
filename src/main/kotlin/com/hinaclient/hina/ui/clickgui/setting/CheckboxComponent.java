package com.hinaclient.hina.ui.clickgui.setting;

import com.hinaclient.hina.setting.BooleanSetting;
import com.hinaclient.hina.ui.Colors;
import com.hinaclient.hina.ui.clickgui.ClickGuiStyle;
import com.hinaclient.hina.ui.clickgui.Component;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;

public class CheckboxComponent extends Component {
    private final BooleanSetting boolSetting;
    private float currentX, currentY;
    private float animationProgress = 0f;

    public CheckboxComponent(BooleanSetting setting, float width, float height) {
        super(setting, width, height);
        this.boolSetting = setting;
    }

    @Override
    public void update() {
        float target = boolSetting.getValue() ? 1.0f : 0.0f;
        animationProgress += (target - animationProgress) * 0.2f;
        if (Math.abs(target - animationProgress) < 0.001f) animationProgress = target;
        super.update();
    }

    @Override
    public void render(Canvas canvas, float x, float y, int mouseX, int mouseY) {
        if (!setting.isVisible()) return;
        this.currentX = x;
        this.currentY = y;

        ClickGuiStyle.drawSettingBackground(canvas, x, y, width, height, ClickGuiStyle.SETTING_BG);
        float pad = ClickGuiStyle.PADDING;
        float switchW = 26f, switchH = 15f;
        float switchX = x + width - switchW - pad;
        float switchY = y + (height - switchH) / 2;
        ClickGuiStyle.drawSettingText(canvas, setting.getName(), x + pad, y + height / 2,
                switchX - x - pad - 6f, ClickGuiStyle.TEXT_SECONDARY);

        try (Paint paint = new Paint()) {
            paint.setColor(Color.makeLerp(ClickGuiStyle.TRACK, Colors.getThemeColor(), animationProgress));
            canvas.drawRRect(RRect.makeXYWH(switchX, switchY, switchW, switchH, switchH / 2), paint);
            float knobX = switchX + switchH / 2 + (switchW - switchH) * animationProgress;
            canvas.drawCircle(knobX, y + height / 2, switchH / 2 - 2f, paint.setColor(ClickGuiStyle.KNOB));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!setting.isVisible()) return false;
        if (isHovered(mouseX, mouseY, currentX, currentY) && button == 0) {
            boolSetting.toggle();
            return true;
        }
        return false;
    }
}
