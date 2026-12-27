package com.hinaclient.hina.ui.clickgui;

import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.setting.*;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.skia.font.Icon;
import com.hinaclient.hina.ui.AnimationUtils;
import com.hinaclient.hina.ui.clickgui.setting.*;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Color;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static com.hinaclient.hina.ui.clickgui.ClickGuiMetrics.*;

final class ModuleButton {
    private static final float SETTINGS_GAP = 4f;
    private final Module module;
    private final List<Component> components = new ArrayList<>();
    private final BindComponent binding;
    private final float[] drawnTops, drawnBottoms;
    private boolean expanded;
    private float enableProgress, expandProgress, hoverProgress;
    private float settingsHeight;
    private float renderedY = Float.NaN;
    private Rect renderedViewport;

    ModuleButton(Module module) {
        this.module = module;
        enableProgress = module.isEnabled() ? 1f : 0f;
        for (Setting<?> setting : module.getSettings()) {
            if (setting instanceof BooleanSetting value) components.add(new CheckboxComponent(value, 0f, SETTING_HEIGHT));
            else if (setting instanceof NumberSetting value) components.add(new SliderComponent(value, 0f, SETTING_HEIGHT));
            else if (setting instanceof ModeSetting value) components.add(new ModeComponent(value, 0f, SETTING_HEIGHT));
            else if (setting instanceof ColorSetting value) components.add(new ColorComponent(value, 0f, COLOR_HEIGHT));
        }
        binding = new BindComponent(module, 0f, SETTING_HEIGHT);
        components.add(binding);
        drawnTops = new float[components.size()];
        drawnBottoms = new float[components.size()];
    }

    void update() {
        enableProgress = animate(enableProgress, module.isEnabled(), 0.23f);
        expandProgress = animate(expandProgress, expanded, 0.24f);
        if (expandProgress == 0f) return;
        settingsHeight = SETTINGS_GAP * 2f;
        for (Component component : components) {
            component.update();
            float height = component.getHeight();
            if (height > 0.5f) settingsHeight += height + SETTINGS_GAP;
        }
    }

    void render(Canvas canvas, Paint paint, Rect viewport, float y, float mx, float my, boolean hoverable) {
        float x = viewport.getLeft(), width = viewport.getWidth();
        float headerBottom = y + MODULE_HEIGHT;
        if (headerBottom > viewport.getTop()) {
            boolean hovered = hoverable && my >= y && my < headerBottom;
            hoverProgress = animate(hoverProgress, hovered, 0.28f);
            if (hoverProgress > 0f || expanded || enableProgress > 0f) {
                int alpha = (int) ((expanded ? 38f : 17f * enableProgress) + 56f * hoverProgress);
                int fill = alpha << 24 | 0xA1B0C6;
                canvas.drawRRect(RRect.makeXYWH(x, y, width, MODULE_HEIGHT, 5f), paint.setColor(fill));
            }
            if (enableProgress > 0f) {
                int alpha = (int) (220 * enableProgress);
                canvas.drawRRect(RRect.makeXYWH(x + 3f, y + 7f, 1.5f, MODULE_HEIGHT - 14f, 0.75f),
                        paint.setColor(alpha << 24 | 0xDCEBFF));
            }
            int text = Color.makeLerp(ClickGuiStyle.TEXT_PRIMARY, ClickGuiStyle.TEXT_MUTED,
                    Math.max(enableProgress, hoverProgress));
            ClickGuiStyle.drawFittedText(canvas, module.getName(), x + 9f, y + 15f, width - 32f,
                    FontManager.INSTANCE.getTextFont(10.5f), paint.setColor(text));
            if (hovered || expanded) {
                canvas.drawString(expanded ? Icon.KEYBOARD_ARROW_UP : Icon.KEYBOARD_ARROW_DOWN,
                        x + width - 15f, y + 15f, FontManager.INSTANCE.getIconFont(10f),
                        paint.setColor(ClickGuiStyle.TEXT_SECONDARY));
            }
        }

        renderedY = y;
        renderedViewport = viewport;
        float clipTop = Math.max(headerBottom, viewport.getTop());
        float clipBottom = Math.min(y + getTotalHeight(), viewport.getBottom());
        if (clipBottom <= clipTop) return;

        canvas.save();
        try {
            canvas.clipRect(Rect.makeLTRB(x, clipTop, viewport.getRight(), clipBottom));
            float componentY = headerBottom + SETTINGS_GAP;
            for (int index = 0; index < components.size(); index++) {
                Component component = components.get(index);
                float height = component.getHeight();
                drawnTops[index] = drawnBottoms[index] = 0f;
                if (height <= 0.5f) continue;
                if (componentY < clipBottom && componentY + height > clipTop) {
                    component.setWidth(width - 10f);
                    component.render(canvas, x + 5f, componentY, (int) mx, (int) my);
                    drawnTops[index] = Math.max(componentY, clipTop);
                    drawnBottoms[index] = Math.min(componentY + height, clipBottom);
                }
                componentY += height + SETTINGS_GAP;
            }
        } finally {
            canvas.restore();
        }
    }

    float getTotalHeight() {
        return MODULE_HEIGHT + settingsHeight * expandProgress;
    }

    boolean mouseClicked(float mx, float my, int button, Rect viewport, float y) {
        if (my < y + MODULE_HEIGHT) {
            boolean leftClick = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (leftClick && mx >= viewport.getRight() - 22f)) {
                expanded = !expanded;
                if (!expanded) resetInput();
                return true;
            }
            if (leftClick) {
                module.toggle();
                return true;
            }
            return false;
        }
        // A scroll/resize before the next draw invalidates the settings' last rendered bounds.
        if (expanded && expandProgress > 0.75f && renderedY == y && renderedViewport == viewport) {
            for (int i = 0; i < components.size(); i++) {
                if (my >= drawnTops[i] && my < drawnBottoms[i]) return components.get(i).mouseClicked(mx, my, button);
            }
        }
        return false;
    }

    void mouseReleased(int button) {
        if (!expanded && expandProgress == 0f) return;
        for (Component component : components) component.mouseReleased(0, 0, button);
    }

    boolean handleKeyPress(int keyCode) {
        return expanded && binding.onKeyPressed(keyCode);
    }

    void resetInput() {
        for (Component component : components) component.mouseReleased(0, 0, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        binding.onKeyPressed(GLFW.GLFW_KEY_ESCAPE);
        renderedY = Float.NaN;
    }

    private static float animate(float current, boolean active, float speed) {
        float target = active ? 1f : 0f;
        float result = AnimationUtils.lerp(current, target, speed);
        return Math.abs(result - target) < 0.003f ? target : result;
    }
}
