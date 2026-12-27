package com.hinaclient.hina.ui.clickgui.setting;

import com.hinaclient.hina.setting.ModeSetting;
import com.hinaclient.hina.skia.SkiaRenderer;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.skia.font.Icon;
import com.hinaclient.hina.ui.clickgui.ClickGuiStyle;
import com.hinaclient.hina.ui.clickgui.Component;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import java.util.List;

public class ModeComponent extends Component {
    private static final float OPTION_HEIGHT = 22f;
    private final ModeSetting modeSetting;
    private float currentX, currentY;
    private boolean expanded = false;
    private float dropdownProgress = 0f;

    public ModeComponent(ModeSetting setting, float width, float height) {
        super(setting, width, height);
        this.modeSetting = setting;
    }

    @Override
    public void update() {
        float target = expanded ? 1f : 0f;
        dropdownProgress += (target - dropdownProgress) * 0.2f;
        if (Math.abs(target - dropdownProgress) < 0.001f) dropdownProgress = target;
        super.update();
    }

    @Override
    public float getHeight() {
        float base = super.getHeight();
        if (!setting.isVisible() || base < 0.01f) return 0;
        if (dropdownProgress > 0.01f) {
            return base + (modeSetting.getModes().size() * OPTION_HEIGHT) * dropdownProgress;
        }
        return base;
    }

    @Override
    public void render(Canvas canvas, float x, float y, int mouseX, int mouseY) {
        if (!setting.isVisible()) return;
        this.currentX = x;
        this.currentY = y;

        ClickGuiStyle.drawSettingBackground(canvas, x, y, width, height, ClickGuiStyle.SETTING_BG);
        float pad = ClickGuiStyle.PADDING;
        float centerY = y + height / 2f;
        String value = modeSetting.getValue();
        float textWidth = FontManager.INSTANCE.getTextFont(10f).measureTextWidth(value);
        float valueWidth = Math.min((width - pad * 2f) * 0.55f, Math.max(48f, textWidth + 22f));
        float valueX = x + width - pad - valueWidth;
        ClickGuiStyle.drawSettingText(canvas, setting.getName(), x + pad, centerY,
                valueX - x - pad - 6f, ClickGuiStyle.TEXT_SECONDARY);
        try (Paint valueBg = new Paint().setColor(ClickGuiStyle.RECESSED)) {
            canvas.drawRRect(RRect.makeXYWH(valueX, centerY - 9f, valueWidth, 18f, 5f), valueBg);
        }
        ClickGuiStyle.drawSettingText(canvas, value, valueX + 6f, centerY, valueWidth - 22f, ClickGuiStyle.TEXT_PRIMARY);
        SkiaRenderer.drawCenteredIcon(canvas, expanded ? Icon.KEYBOARD_ARROW_UP : Icon.KEYBOARD_ARROW_DOWN,
                x + width - pad - 9f, centerY, 12f, ClickGuiStyle.TEXT_MUTED);

        if (dropdownProgress > 0.01f) {
            List<String> modes = modeSetting.getModes();
            float listHeight = modes.size() * OPTION_HEIGHT;
            float listY = y + height;
            canvas.save();
            try {
                canvas.clipRect(Rect.makeXYWH(x, listY, width, listHeight * dropdownProgress));
                for (int i = 0; i < modes.size(); i++) {
                    String mode = modes.get(i);
                    boolean selected = mode.equals(value);
                    float optY = listY + i * OPTION_HEIGHT;
                    boolean hover = isHovered(mouseX, mouseY, x + 4f, optY, width - 8f, OPTION_HEIGHT);
                    int background = selected ? ClickGuiStyle.SETTING_ACTIVE
                            : hover ? ClickGuiStyle.SETTING_HOVER : ClickGuiStyle.SETTING_BG;
                    ClickGuiStyle.drawSettingBackground(canvas, x + 4f, optY, width - 8f, OPTION_HEIGHT, background);
                    ClickGuiStyle.drawSettingText(canvas, mode, x + 12f, optY + OPTION_HEIGHT / 2f, width - 24f,
                            selected ? ClickGuiStyle.TEXT_PRIMARY : ClickGuiStyle.TEXT_SECONDARY);
                }
            } finally {
                canvas.restore();
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!setting.isVisible()) return false;
        if (expanded) {
            if (dropdownProgress > 0.5f) {
                float startY = currentY + height;
                List<String> modes = modeSetting.getModes();
                for (int i = 0; i < modes.size(); i++) {
                    float optY = startY + i * OPTION_HEIGHT;
                    if (mouseX >= currentX + 4 && mouseX <= currentX + width - 4
                            && mouseY >= optY && mouseY <= optY + OPTION_HEIGHT) {
                        modeSetting.setValue(modes.get(i));
                        expanded = false;
                        return true;
                    }
                }
            }
            expanded = false;
            return true;
        }
        if (isHovered(mouseX, mouseY, currentX, currentY)) {
            if (button == 0) {
                expanded = true;
                return true;
            }
        }
        return false;
    }
}
