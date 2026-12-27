package com.hinaclient.hina.ui.clickgui.setting;

import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.ui.Colors;
import com.hinaclient.hina.ui.clickgui.ClickGuiStyle;
import com.hinaclient.hina.ui.clickgui.Component;
import io.github.humbleui.skija.Canvas;
import org.lwjgl.glfw.GLFW;

public class BindComponent extends Component {
    private final Module module;
    private boolean listening;
    private float currentX, currentY;

    public BindComponent(Module module, float width, float height) {
        super(null, width, height);
        this.module = module;
    }

    @Override
    public void render(Canvas canvas, float x, float y, int mouseX, int mouseY) {
        this.currentX = x;
        this.currentY = y;

        boolean hover = isHovered(mouseX, mouseY, x, y);
        ClickGuiStyle.drawSettingBackground(canvas, x, y, width, height,
                hover ? ClickGuiStyle.SETTING_HOVER : ClickGuiStyle.SETTING_BG);

        String key = module.getKey() == -1 ? null : GLFW.glfwGetKeyName(module.getKey(), 0);
        if (key == null && module.getKey() != -1) {
            key = "Key#" + module.getKey();
        }
        String text;
        if (listening) {
            text = "PRESS KEY";
        } else if (key != null) {
            text = key.toUpperCase();
        } else {
            text = "NONE";
        }

        float pad = ClickGuiStyle.PADDING;
        int color = listening ? Colors.getThemeColor() : ClickGuiStyle.TEXT_SECONDARY;
        ClickGuiStyle.drawSettingPair(canvas, "Keybind", text, x + pad, y + height / 2, width - pad * 2,
                color, listening ? color : ClickGuiStyle.TEXT_PRIMARY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isHovered(mouseX, mouseY, currentX, currentY) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            listening = !listening;
            return true;
        }
        return false;
    }

    public boolean onKeyPressed(int key) {
        if (listening) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                listening = false;
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                module.setKey(-1);
                listening = false;
            } else {
                module.setKey(key);
                listening = false;
            }
            return true;
        }
        return false;
    }
}
