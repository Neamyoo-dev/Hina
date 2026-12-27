package com.hinaclient.hina.ui;

import com.hinaclient.hina.MioHr;
import com.hinaclient.hina.event.EventBus;
import com.hinaclient.hina.event.EventListener;
import com.hinaclient.hina.event.skia.EventSkiaDrawScene;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.module.impl.render.ClickGuiModule;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.ui.hud.HudElement;
import com.hinaclient.hina.ui.hud.HudPlacement.Bounds;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class EditScreen extends Screen {
    private static final float SNAP_DISTANCE = 4f;
    private static final float TOOLBAR_WIDTH = 276f, TOOLBAR_HEIGHT = 34f, DONE_WIDTH = 48f;
    private static final int SCRIM = 0x660A0D14;
    private static final int PANEL = 0xF219202A;
    private static final int OUTLINE = 0x6CE2EAF7;
    private static final int SELECTION = 0xFF9BBEFF;
    private static final int TEXT = 0xFFF2F5FB;
    private static final int MUTED = 0xFFB4C0D2;

    private final List<Widget> widgets = new ArrayList<>();
    // Use the same geometry and z-order for drawing and hit testing.
    private List<Preview> drawn = List.of();
    private Widget selected;
    private Widget dragging;
    private double grabX, grabY;
    private float guideX = Float.NaN, guideY = Float.NaN;
    private int mouseX, mouseY;
    private boolean subscribed, dirty;

    public EditScreen() {
        super(Component.literal("Edit HUD"));
        for (Module module : MioHr.getINSTANCE().moduleManager.getModules()) {
            if (module instanceof HudElement element) widgets.add(new Widget(module, element));
        }
    }

    @Override
    public void added() {
        super.added();
        if (!subscribed) {
            EventBus.INSTANCE.register(this);
            subscribed = true;
        }
    }

    @Override
    public void resize(int width, int height) {
        endDrag();
        drawn = List.of();
        super.resize(width, height);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The Skia overlay dims the scene without blurring the game or the previews.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @EventListener
    public void onSkiaRender(EventSkiaDrawScene event) {
        if (minecraft.screen != this || width <= 0 || height <= 0) return;

        List<Preview> previews = new ArrayList<>(widgets.size());
        for (Widget widget : widgets) {
            Bounds bounds = getBounds(widget);
            if (bounds.width() > 0f && bounds.height() > 0f) previews.add(new Preview(widget, bounds));
        }
        Bounds toolbar = toolbarBounds();
        Preview hovered = toolbar.contains(mouseX, mouseY) ? null : hitTest(previews, mouseX, mouseY);

        Canvas canvas = event.getCanvas();
        int saved = canvas.getSaveCount();
        canvas.save();
        try (Paint paint = new Paint().setAntiAlias(true)) {
            float scale = minecraft.getWindow().getGuiScale();
            canvas.scale(scale, scale);
            Rect viewport = Rect.makeWH(width, height);
            canvas.clipRect(viewport);
            canvas.drawRect(viewport, paint.setColor(SCRIM));
            drawGuides(canvas, paint);
            for (Preview preview : previews) {
                int beforePreview = canvas.getSaveCount();
                canvas.save();
                try {
                    preview.widget().element().renderHudPreview(canvas, preview.bounds());
                } finally {
                    canvas.restoreToCount(beforePreview);
                }
                boolean active = preview.widget() == selected;
                paint.setMode(PaintMode.STROKE).setStrokeWidth(active ? 1.4f : 1f)
                        .setColor(active ? SELECTION : preview == hovered ? TEXT : OUTLINE);
                drawRounded(canvas, paint, preview.bounds(), 4f);
            }
            paint.setMode(PaintMode.FILL);
            drawToolbar(canvas, paint, toolbar);
            drawn = previews;
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        if (dragging != null) return true;
        double x = event.x(), y = event.y();
        Bounds toolbar = toolbarBounds();
        if (toolbar.contains(x, y)) {
            if (doneBounds(toolbar).contains(x, y)) onClose();
            return true;
        }
        Preview hit = hitTest(drawn, x, y);
        if (hit == null) {
            selected = null;
            return super.mouseClicked(event, doubleClick);
        }
        selected = dragging = hit.widget();
        grabX = x - hit.bounds().x();
        grabY = y - hit.bounds().y();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || dragging == null) {
            return super.mouseDragged(event, deltaX, deltaY);
        }
        Bounds bounds = getBounds(dragging);
        // Minecraft's drag event carries modifiers from the original press, not their current state.
        var window = minecraft.getWindow();
        boolean free = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
        Snap x = snap((float) (event.x() - grabX), width, bounds.width(), free);
        Snap y = snap((float) (event.y() - grabY), height, bounds.height(), free);
        guideX = x.guide();
        guideY = y.guide();
        moveWidget(dragging, bounds, x.position(), y.position());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || dragging == null) return super.mouseReleased(event);
        endDrag();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation()) {
            onClose();
            return true;
        }
        if (dragging == null) {
            if (event.key() == GLFW.GLFW_KEY_TAB && !widgets.isEmpty()) {
                int step = event.hasShiftDown() ? -1 : 1;
                int index = selected == null ? (step > 0 ? -1 : 0) : widgets.indexOf(selected);
                selected = widgets.get(Math.floorMod(index + step, widgets.size()));
                return true;
            }
            if (selected != null) {
                if (event.key() == GLFW.GLFW_KEY_R) {
                    dirty |= selected.element().getHudPlacement().reset();
                    return true;
                }
                int dx = event.isLeft() ? -1 : event.isRight() ? 1 : 0;
                int dy = event.isUp() ? -1 : event.isDown() ? 1 : 0;
                if (dx != 0 || dy != 0) {
                    Bounds bounds = getBounds(selected);
                    moveWidget(selected, bounds, bounds.x() + dx, bounds.y() + dy);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        if (subscribed) {
            EventBus.INSTANCE.unregister(this);
            subscribed = false;
        }
        endDrag();
        drawn = List.of();
        if (dirty) {
            dirty = false;
            MioHr.getINSTANCE().configManager.save();
        }
        super.removed();
    }

    private Bounds getBounds(Widget widget) {
        return widget.element().getHudBounds(width, height, true);
    }

    private void moveWidget(Widget widget, Bounds bounds, float x, float y) {
        dirty |= widget.element().getHudPlacement().moveTo(x, y, bounds.width(), bounds.height(), width, height);
    }

    private void endDrag() {
        dragging = null;
        guideX = guideY = Float.NaN;
    }

    private static Preview hitTest(List<Preview> previews, double x, double y) {
        for (int i = previews.size() - 1; i >= 0; i--) {
            Preview preview = previews.get(i);
            if (preview.bounds().contains(x, y)) return preview;
        }
        return null;
    }

    private static Snap snap(float proposed, float viewport, float size, boolean free) {
        float travel = Math.max(0f, viewport - size);
        float position = Math.clamp(proposed, 0f, travel);
        if (free || travel <= 0f) return new Snap(position, Float.NaN);

        float center = travel / 2f;
        float toCenter = Math.abs(position - center);
        float toEnd = travel - position;
        if (toCenter <= SNAP_DISTANCE && toCenter <= Math.min(position, toEnd)) {
            return new Snap(center, viewport / 2f);
        }
        if (position <= SNAP_DISTANCE && position <= toEnd) return new Snap(0f, 0.5f);
        if (toEnd <= SNAP_DISTANCE) return new Snap(travel, viewport - 0.5f);
        return new Snap(position, Float.NaN);
    }

    private void drawGuides(Canvas canvas, Paint paint) {
        paint.setColor(0x889BBEFF).setStrokeWidth(1f);
        if (Float.isFinite(guideX)) canvas.drawLine(guideX, 0f, guideX, height, paint);
        if (Float.isFinite(guideY)) canvas.drawLine(0f, guideY, width, guideY, paint);
    }

    private Bounds toolbarBounds() {
        float preferred = ClickGuiModule.getUiScale();
        float margin = Math.min(8f * preferred, Math.min(width, height) / 8f);
        float scale = Math.min(preferred, Math.min((width - margin * 2f) / TOOLBAR_WIDTH, height * 0.4f / TOOLBAR_HEIGHT));
        float panelWidth = TOOLBAR_WIDTH * scale;
        float panelHeight = TOOLBAR_HEIGHT * scale;
        return new Bounds(margin, height - margin - panelHeight, panelWidth, panelHeight);
    }

    private static Bounds doneBounds(Bounds toolbar) {
        float buttonWidth = DONE_WIDTH * toolbar.width() / TOOLBAR_WIDTH;
        return new Bounds(toolbar.right() - buttonWidth, toolbar.y(), buttonWidth, toolbar.height());
    }

    private void drawToolbar(Canvas canvas, Paint paint, Bounds toolbar) {
        float scale = toolbar.height() / TOOLBAR_HEIGHT;
        if (scale <= 0f) return;
        boolean doneHovered = doneBounds(toolbar).contains(mouseX, mouseY);
        canvas.save();
        try {
            canvas.translate(toolbar.x(), toolbar.y());
            canvas.scale(scale, scale);
            Bounds local = new Bounds(0f, 0f, TOOLBAR_WIDTH, TOOLBAR_HEIGHT);
            Bounds done = doneBounds(local);
            drawRounded(canvas, paint.setColor(PANEL), local, 6f);
            drawRounded(canvas, paint.setColor(doneHovered ? 0xFF4C6690 : 0xFF314765), done, 6f);
            if (!FontManager.INSTANCE.isInitialized() || toolbar.height() < 12f) return;

            Font font = FontManager.INSTANCE.getTextFont(11f);
            float doneWidth = font.measureTextWidth("Done");
            canvas.drawString("Done", done.x() + (DONE_WIDTH - doneWidth) / 2f,
                    (TOOLBAR_HEIGHT + font.getMetrics().getCapHeight()) / 2f, font, paint.setColor(TEXT));
            float textWidth = done.x() - 16f;
            String title = widgets.isEmpty() ? "No HUD widgets" : "Edit HUD";
            if (selected != null) {
                String name = selected.module().getName() + (selected.module().isEnabled() ? "" : " (off)");
                if (font.measureTextWidth(name) <= textWidth) title = name;
            }
            canvas.drawString(title, 8f, 13f, font, paint.setColor(TEXT));
            Font hintFont = FontManager.INSTANCE.getTextFont(9f);
            canvas.drawString("Drag / Tab / Arrows / R reset / Shift free", 8f, 26f, hintFont, paint.setColor(MUTED));
        } finally {
            canvas.restore();
        }
    }

    private static void drawRounded(Canvas canvas, Paint paint, Bounds bounds, float radius) {
        float r = Math.min(radius, Math.min(bounds.width(), bounds.height()) / 2f);
        canvas.drawRRect(RRect.makeXYWH(bounds.x(), bounds.y(), bounds.width(), bounds.height(), r), paint);
    }

    private record Widget(Module module, HudElement element) {}
    private record Preview(Widget widget, Bounds bounds) {}
    private record Snap(float position, float guide) {}
}
