package com.hinaclient.hina.ui.clickgui;

import com.hinaclient.hina.MioHr;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.module.impl.render.ClickGuiModule;
import com.hinaclient.hina.skia.SkiaRenderer;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.skia.font.Icon;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.hinaclient.hina.ui.clickgui.ClickGuiMetrics.*;

public final class Panel implements AutoCloseable {
    private static final int PRIMARY = 0xFFF2F5FA;
    private static final int MUTED = 0xFF9BA4B1;
    private static final int RULE = 0x2495A2B5;
    private static final float SCROLL_STEP = 25f;

    private final List<Column> columns = new ArrayList<>();
    private final Paint paint = new Paint().setAntiAlias(true);
    private final LiquidGlassRenderer glass = new LiquidGlassRenderer();
    private final long openedAt = System.nanoTime();
    private ClickGuiLayout layout;
    private int layoutWidth, layoutHeight;
    private float layoutUiScale;
    private boolean leftPressActive;
    private String searchQuery = "";
    private boolean searchFocused;

    public Panel() {
        for (Category category : Category.values()) {
            List<Module> modules = MioHr.getINSTANCE().moduleManager.getModulesByCategory(category);
            if (!modules.isEmpty()) columns.add(new Column(category, modules));
        }
    }

    public void render(Canvas canvas, int mouseX, int mouseY, int width, int height, float guiScale) {
        if (columns.isEmpty() || width <= 0 || height <= 0) return;
        // The size slider itself must not move under the cursor while being dragged.
        float uiScale = leftPressActive ? layoutUiScale : ClickGuiModule.getUiScale();
        if (layout == null || width != layoutWidth || height != layoutHeight || uiScale != layoutUiScale) {
            layout = ClickGuiLayout.calculate(width, height, columns.size(), uiScale);
            layoutWidth = width;
            layoutHeight = height;
            layoutUiScale = uiScale;
        }
        float mx = mouseX / layout.scale();
        float my = mouseY / layout.scale();
        boolean animated = ClickGuiModule.isLiquidAnimationEnabled();
        float seconds = (System.nanoTime() - openedAt) / 1_000_000_000f;

        canvas.save();
        try {
            canvas.scale(guiScale, guiScale);
            // A flat scrim leaves the world visible; no framebuffer snapshot or blur layer.
            canvas.drawColor(0x8C07090D);
            canvas.scale(layout.scale(), layout.scale());
            drawToolbar(canvas, mx, my);
            for (int index = 0; index < columns.size(); index++) {
                Column column = columns.get(index);
                column.update(layout.columnX(index), layout.top(), layout.maxColumnHeight());
                drawColumn(canvas, column, mx, my, seconds, index * 1.7f, animated);
            }
        } finally {
            canvas.restore();
        }
    }

    private void drawToolbar(Canvas canvas, float mx, float my) {
        Rect search = layout.search();
        boolean hovered = search.contains(mx, my);
        drawPill(canvas, search, searchFocused || hovered);
        SkiaRenderer.drawCenteredIcon(canvas, Icon.SEARCH, search.getLeft() + 11f,
                search.getTop() + TOOLBAR_HEIGHT / 2f, 11f, MUTED);
        String text = searchQuery.isEmpty() ? "Search modules" : searchQuery;
        Font font = FontManager.INSTANCE.getTextFont(9f);
        float baseline = search.getTop() + 15f;
        ClickGuiStyle.drawFittedText(canvas, text, search.getLeft() + 21f, baseline, search.getWidth() - 65f,
                font, paint.setColor(searchQuery.isEmpty() ? MUTED : PRIMARY));
        canvas.drawString("CTRL K", search.getRight() - 34f, baseline, FontManager.INSTANCE.getTextFont(7.5f),
                paint.setColor(MUTED));
        drawAction(canvas, layout.hudAction(), Icon.WIDGETS, mx, my);
        drawAction(canvas, layout.closeAction(), Icon.CLOSE, mx, my);
    }

    private void drawPill(Canvas canvas, Rect bounds, boolean highlight) {
        canvas.drawRRect(RRect.makeXYWH(bounds.getLeft(), bounds.getTop(), bounds.getWidth(), bounds.getHeight(), 8f),
                paint.setColor(highlight ? 0xD1363D49 : 0xCF1A1E27));
    }

    private void drawAction(Canvas canvas, Rect bounds, String glyph, float mx, float my) {
        boolean hovered = bounds.contains(mx, my);
        drawPill(canvas, bounds, hovered);
        SkiaRenderer.drawCenteredIcon(canvas, glyph, bounds.getLeft() + TOOLBAR_HEIGHT / 2f,
                bounds.getTop() + TOOLBAR_HEIGHT / 2f, 12f, hovered ? PRIMARY : MUTED);
    }

    private void drawColumn(Canvas canvas, Column column, float mx, float my, float seconds, float phase, boolean animated) {
        Rect shell = column.shell;
        Rect viewport = column.viewport;
        glass.draw(canvas, shell, seconds, phase, animated);

        float x = shell.getLeft(), y = shell.getTop();
        SkiaRenderer.drawCenteredIcon(canvas, column.category.getIcon(), x + 17f, y + 17f, 12f, PRIMARY);
        canvas.drawString(column.category.getName(), x + 30f, y + 21f, FontManager.INSTANCE.getTextFont(11f),
                paint.setColor(PRIMARY));
        canvas.drawString(column.countText, shell.getRight() - 22f, y + 21f, FontManager.INSTANCE.getTextFont(8f),
                paint.setColor(MUTED));
        canvas.drawRect(column.rule, paint.setColor(RULE));

        if (column.visible.isEmpty()) {
            canvas.drawString("No matches", x + 13f, viewport.getTop() + 15f, FontManager.INSTANCE.getTextFont(9f),
                    paint.setColor(MUTED));
            return;
        }

        canvas.save();
        try {
            canvas.clipRect(viewport);
            boolean hovered = viewport.contains(mx, my);
            float itemY = viewport.getTop() - column.scroll;
            for (ModuleButton module : column.visible) {
                float bottom = itemY + module.getTotalHeight();
                if (itemY >= viewport.getBottom()) break;
                if (bottom > viewport.getTop()) {
                    module.render(canvas, paint, viewport, itemY, mx, my, hovered);
                }
                itemY = bottom + MODULE_GAP;
            }
        } finally {
            canvas.restore();
        }
        if (column.maxScroll > 0f) {
            float height = viewport.getHeight();
            float thumb = Math.max(10f, height * height / (height + column.maxScroll));
            float thumbY = viewport.getTop() + (height - thumb) * column.scroll / column.maxScroll;
            canvas.drawRRect(RRect.makeXYWH(viewport.getRight() + 2f, thumbY, 2f, thumb, 1f),
                    paint.setColor(0x80B9C6D6));
        }
    }

    public boolean mouseClicked(double x, double y, int button) {
        if (layout == null) return false;
        float mx = (float) x / layout.scale(), my = (float) y / layout.scale();
        searchFocused = button == GLFW.GLFW_MOUSE_BUTTON_LEFT && layout.search().contains(mx, my);
        if (searchFocused) return true;
        for (Column column : columns) {
            if (!column.viewport.contains(mx, my)) continue;
            float itemY = column.viewport.getTop() - column.scroll;
            for (ModuleButton module : column.visible) {
                float bottom = itemY + module.getTotalHeight();
                if (my >= itemY && my < bottom) {
                    boolean handled = module.mouseClicked(mx, my, button, column.viewport, itemY);
                    if (handled && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) leftPressActive = true;
                    return handled;
                }
                if (itemY > my) break;
                itemY = bottom + MODULE_GAP;
            }
            return false;
        }
        return false;
    }

    public boolean isHudAction(double x, double y) {
        return layout != null && layout.hudAction().contains((float) x / layout.scale(), (float) y / layout.scale());
    }

    public boolean isCloseAction(double x, double y) {
        return layout != null && layout.closeAction().contains((float) x / layout.scale(), (float) y / layout.scale());
    }

    public void mouseReleased(int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) leftPressActive = false;
        for (Column column : columns) for (Entry entry : column.entries) entry.button().mouseReleased(button);
    }

    public boolean mouseScrolled(double x, double y, double delta) {
        if (layout == null) return false;
        float mx = (float) x / layout.scale(), my = (float) y / layout.scale();
        for (Column column : columns) {
            if (column.shell.contains(mx, my) && column.maxScroll > 0f) {
                column.scroll = Math.clamp(column.scroll - (float) delta * SCROLL_STEP, 0f, column.maxScroll);
                return true;
            }
        }
        return false;
    }

    public boolean handleKeyPress(int keyCode, boolean control) {
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) searchFocused = false;
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
                searchQuery = searchQuery.substring(0, searchQuery.offsetByCodePoints(searchQuery.length(), -1));
                applySearch();
            }
            return true;
        }
        for (Column column : columns) for (ModuleButton button : column.visible) {
            if (button.handleKeyPress(keyCode)) return true;
        }
        if (control && keyCode == GLFW.GLFW_KEY_K) {
            searchFocused = true;
            return true;
        }
        return false;
    }

    public boolean handleCharTyped(String text) {
        if (!searchFocused || text.isEmpty() || text.codePoints().anyMatch(Character::isISOControl)) return false;
        if (searchQuery.length() + text.length() <= 64) {
            searchQuery += text;
            applySearch();
        }
        return true;
    }

    private void applySearch() {
        String query = searchQuery.toLowerCase(Locale.ROOT);
        for (Column column : columns) column.filter(query);
    }

    @Override
    public void close() {
        glass.close();
        paint.close();
    }

    private record Entry(ModuleButton button, String name) {}

    private static final class Column {
        private final Category category;
        private final List<Entry> entries = new ArrayList<>();
        private final List<ModuleButton> visible = new ArrayList<>();
        private String countText;
        private Rect shell, viewport, rule;
        private float scroll, maxScroll;

        Column(Category category, List<Module> modules) {
            this.category = category;
            for (Module module : modules) {
                entries.add(new Entry(new ModuleButton(module), module.getName().toLowerCase(Locale.ROOT)));
            }
            filter("");
        }

        void filter(String query) {
            visible.clear();
            for (Entry entry : entries) {
                entry.button().resetInput();
                if (entry.name().contains(query)) visible.add(entry.button());
            }
            countText = Integer.toString(visible.size());
            scroll = 0f;
        }

        void update(float x, float y, float maxHeight) {
            float height = 0f;
            for (ModuleButton module : visible) {
                module.update();
                height += module.getTotalHeight() + MODULE_GAP;
            }
            float content = Math.max(MODULE_HEIGHT, height - MODULE_GAP);
            float viewHeight = Math.min(content, maxHeight - HEADER_HEIGHT - COLUMN_PADDING);
            float total = HEADER_HEIGHT + COLUMN_PADDING + viewHeight;
            if (shell == null || shell.getLeft() != x || shell.getTop() != y || shell.getBottom() != y + total) {
                shell = Rect.makeXYWH(x, y, COLUMN_WIDTH, total);
                viewport = Rect.makeXYWH(x + COLUMN_PADDING, y + HEADER_HEIGHT,
                        COLUMN_WIDTH - COLUMN_PADDING * 2f, viewHeight);
                rule = Rect.makeXYWH(x + 11f, y + HEADER_HEIGHT - 3f, COLUMN_WIDTH - 22f, 1f);
            }
            maxScroll = content - viewHeight;
            scroll = Math.clamp(scroll, 0f, maxScroll);
        }
    }
}
