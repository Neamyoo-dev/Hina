/*
 * Hina Client
 * Copyright (C) 2026 Hina Client
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.hinaclient.hina.module.impl.render;

import com.hinaclient.hina.MioHr;
import com.hinaclient.hina.event.EventListener;
import com.hinaclient.hina.event.skia.EventSkiaDrawScene;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.setting.BooleanSetting;
import com.hinaclient.hina.setting.ColorSetting;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.ui.EditScreen;
import com.hinaclient.hina.ui.hud.HudElement;
import com.hinaclient.hina.ui.hud.HudPlacement;
import com.hinaclient.hina.ui.hud.HudStyle;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.FontMetrics;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModuleList extends Module implements HudElement {
    private static final float ROW_HEIGHT = 14f;
    private static final float SPACING = 1f;
    private static final float LEFT_PADDING = 5f;
    private static final float RIGHT_PADDING = 7f;
    private static final float ICON_SIZE = 10f;
    private static final float ICON_SLOT = ICON_SIZE + 3f;

    private final BooleanSetting showIcon = new BooleanSetting("Icon", false);
    private final BooleanSetting useThemeColor = new BooleanSetting("Use Theme Color", false);
    private final ColorSetting textColor = new ColorSetting("Text Color", HudStyle.TEXT_PRIMARY);
    private final HudPlacement placement = new HudPlacement(true, false, 7f, 7f);

    private record Row(Module module, float nameWidth) {
        float width(boolean icons) {
            return LEFT_PADDING + (icons ? ICON_SLOT : 0f) + nameWidth + RIGHT_PADDING;
        }
    }

    private final Map<String, Float> nameWidths = new HashMap<>();
    private final List<Row> sortedRows = new ArrayList<>();
    private final List<Row> enabledRows = new ArrayList<>();
    private List<Module> registered = List.of();
    private List<Row> samples = List.of();
    private Font textFont, iconFont;
    private float textBaseline, iconBaseline;

    public ModuleList() {
        super("ModuleList", Category.RENDER);
        addSetting(showIcon);
        addSetting(useThemeColor);
        addSetting(textColor.setVisibility(() -> !useThemeColor.getValue()));
    }

    @EventListener
    public void onDraw(EventSkiaDrawScene event) {
        if (client.screen instanceof EditScreen) return;

        List<Row> rows = visibleRows(false);
        if (rows.isEmpty()) return;

        var window = client.getWindow();
        float uiScale = ClickGuiModule.getUiScale();
        var bounds = boundsFor(rows, window.getGuiScaledWidth(), window.getGuiScaledHeight(), uiScale);
        Canvas canvas = event.getCanvas();
        canvas.save();
        try {
            float scale = window.getGuiScale();
            canvas.scale(scale, scale);
            drawRows(canvas, bounds, rows, uiScale);
        } finally {
            canvas.restore();
        }
    }

    @Override
    public HudPlacement getHudPlacement() {
        return placement;
    }

    @Override
    public HudPlacement.Bounds getHudBounds(float viewportWidth, float viewportHeight, boolean preview) {
        return boundsFor(visibleRows(preview), viewportWidth, viewportHeight, ClickGuiModule.getUiScale());
    }

    @Override
    public void renderHudPreview(Canvas canvas, HudPlacement.Bounds bounds) {
        drawRows(canvas, bounds, visibleRows(true), ClickGuiModule.getUiScale());
    }

    private HudPlacement.Bounds boundsFor(List<Row> rows, float viewportWidth, float viewportHeight, float scale) {
        if (rows.isEmpty()) return placement.resolve(viewportWidth, viewportHeight, 0f, 0f);

        float width = rows.getFirst().width(showIcon.getValue());
        int capacity = Math.max(1, (int) ((viewportHeight / scale + SPACING) / (ROW_HEIGHT + SPACING)));
        float height = Math.min(rows.size(), capacity) * (ROW_HEIGHT + SPACING) - SPACING;
        return placement.resolve(viewportWidth, viewportHeight, width * scale, height * scale);
    }

    private List<Row> visibleRows(boolean preview) {
        if (!FontManager.INSTANCE.isInitialized()) return List.of();

        // Filtering a pre-sorted catalog keeps toggles immediate without remeasuring or sorting each frame.
        Font font = FontManager.INSTANCE.getTextFont(9.5f);
        List<Module> modules = MioHr.getINSTANCE().moduleManager.getModules();
        if (textFont != font || !registered.equals(modules)) {
            if (textFont != font) {
                textFont = font;
                textBaseline = baseline(font);
                nameWidths.clear();
            }
            registered = List.copyOf(modules);
            sortedRows.clear();
            for (Module module : registered) {
                String name = module.getName();
                if ("ClickGUI".equals(name) || "ModuleList".equals(name)) continue;
                sortedRows.add(new Row(module, nameWidths.computeIfAbsent(name, font::measureTextWidth)));
            }
            sortedRows.sort(Comparator.comparingDouble(Row::nameWidth).reversed());
            // Use real names spanning the full width range without changing any module's state.
            samples = sortedRows.size() < 3 ? List.copyOf(sortedRows)
                    : List.of(sortedRows.getFirst(), sortedRows.get(sortedRows.size() / 2), sortedRows.getLast());
        }

        enabledRows.clear();
        if (isEnabled()) {
            for (Row row : sortedRows) {
                if (row.module().isEnabled()) enabledRows.add(row);
            }
        }
        return preview && enabledRows.isEmpty() ? samples : enabledRows;
    }

    private static float baseline(Font font) {
        FontMetrics metrics = font.getMetrics();
        return (ROW_HEIGHT - metrics.getAscent() - metrics.getDescent()) / 2f;
    }

    private void drawRows(Canvas canvas, HudPlacement.Bounds bounds, List<Row> rows, float scale) {
        if (rows.isEmpty() || bounds.width() <= 0f || bounds.height() <= 0f) return;

        boolean icons = showIcon.getValue();
        if (icons) {
            Font font = FontManager.INSTANCE.getIconFont(ICON_SIZE);
            if (iconFont != font) {
                iconFont = font;
                iconBaseline = baseline(font);
            }
        }
        int foreground = useThemeColor.getValue() ? ClickGuiModule.getThemeColor() : textColor.getValue();

        canvas.save();
        try (Paint background = new Paint().setAntiAlias(true).setColor(HudStyle.BACKGROUND);
             Paint ink = new Paint().setAntiAlias(true).setColor(foreground)) {
            canvas.clipRect(Rect.makeXYWH(bounds.x(), bounds.y(), bounds.width(), bounds.height()));
            canvas.translate(bounds.right(), bounds.y());
            canvas.scale(scale, scale);
            float visibleHeight = bounds.height() / scale;
            float y = 0f;
            for (Row row : rows) {
                if (y >= visibleHeight) break;
                float width = row.width(icons);
                float x = -width;
                canvas.drawRRect(RRect.makeXYWH(x, y, width, ROW_HEIGHT, HudStyle.RADIUS), background);
                canvas.drawRRect(RRect.makeXYWH(-3.25f, y + 3f, 1.25f, ROW_HEIGHT - 6f, 0.625f), ink);
                if (icons) {
                    canvas.drawString(row.module().getCategory().getIcon(), x + LEFT_PADDING, y + iconBaseline, iconFont, ink);
                }
                canvas.drawString(row.module().getName(), -RIGHT_PADDING - row.nameWidth(), y + textBaseline, textFont, ink);
                y += ROW_HEIGHT + SPACING;
            }
        } finally {
            canvas.restore();
        }
    }
}
