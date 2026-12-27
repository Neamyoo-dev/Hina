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

import com.hinaclient.hina.event.EventListener;
import com.hinaclient.hina.event.impl.AttackEvent;
import com.hinaclient.hina.event.skia.EventSkiaDrawScene;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.skia.font.FontManager;
import com.hinaclient.hina.ui.EditScreen;
import com.hinaclient.hina.ui.hud.HudElement;
import com.hinaclient.hina.ui.hud.HudPlacement;
import com.hinaclient.hina.ui.hud.HudStyle;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.Color;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;

public class TargetHud extends Module implements HudElement {
    private static final float HUD_WIDTH = 158f;
    private static final float HUD_HEIGHT = 36f;
    private static final float CONTENT_LEFT = 38f;
    private static final float CONTENT_RIGHT = HUD_WIDTH - 9f;
    private static final float EFFECT_STEP = 6f;
    private static final int MAX_EFFECTS = 4;
    private static final int MAX_CACHED_HEADS = 16;
    private static final long TARGET_TIMEOUT_MS = 30_000L;
    private static final long DAMAGE_FLASH_MS = 240L;
    private static final int HEAD_FRAME = 0xFF303033;
    private static final int HEAD_BACKGROUND = 0xFF161618;
    private static final int HEAD_SYMBOL = 0xFF68696E;
    private static final int BAR_TRACK = 0xFF37373B;
    private static final int BAR_FILL = 0xFFCFD0D3;
    private static final int BAR_DAMAGE = 0xFFBC8589;
    private static final RRect CARD = RRect.makeXYWH(0f, 0f, HUD_WIDTH, HUD_HEIGHT, HudStyle.RADIUS);
    private static final RRect ACCENT = RRect.makeXYWH(HUD_WIDTH - 3.25f, 8f, 1.25f, HUD_HEIGHT - 16f, 0.625f);
    private static final RRect HEAD = RRect.makeXYWH(4f, 4f, 28f, 28f, HudStyle.RADIUS);
    private static final RRect FACE = RRect.makeXYWH(5f, 5f, 26f, 26f, HudStyle.RADIUS - 1f);
    private static final RRect PLACEHOLDER_SHOULDERS = RRect.makeXYWH(11.5f, 19f, 13f, 5.5f, 2.75f);
    private static final Rect FACE_RECT = Rect.makeXYWH(5f, 5f, 26f, 26f);
    private static final int[] NO_EFFECTS = {};
    private static final Card PREVIEW = new Card("Target preview", "17.5 HP", "3.2 m", null,
            0.875f, 0f, new int[]{0xFF8AA895, 0xFF9993AF});

    private final LinkedHashMap<UUID, Image> headCache = new LinkedHashMap<>(16, 0.75f, true);
    private final HudPlacement hudPlacement = new HudPlacement(false, false, 8f, 48f);
    private LivingEntity target;
    private long lastSeenTime;
    private long damageFlashUntil;
    private float lastHp = -1f;
    private float hpAnim;
    private float displayAnim;
    private int displayedHpTenths = -1;
    private int displayedDistanceTenths = -1;
    private String hpText = "";
    private String distanceText = "";

    private record Card(String name, String hp, String distance, Image head, float hpFraction,
                        float damageFlash, int[] effects) {}

    public TargetHud() {
        super("TargetHud", Category.RENDER);
    }

    @EventListener
    public void render(EventSkiaDrawScene event) {
        if (client.screen instanceof EditScreen || target == null) return;
        long now = Util.getMillis();
        if (client.level == null || target.level() != client.level || now - lastSeenTime >= TARGET_TIMEOUT_MS) {
            clearTarget();
            return;
        }

        float hp = target.getHealth();
        float maxHp = target.getMaxHealth();
        float fraction = maxHp > 0f ? Mth.clamp(hp / maxHp, 0f, 1f) : 0f;
        if (lastHp < 0f) {
            hpAnim = fraction;
        } else {
            if (hp < lastHp) damageFlashUntil = now + DAMAGE_FLASH_MS;
            hpAnim = Mth.lerp(0.15f, hpAnim, fraction);
        }
        lastHp = hp;
        float flash = Math.max(0f, (damageFlashUntil - now) / (float) DAMAGE_FLASH_MS);
        displayAnim = Mth.lerp(0.16f, displayAnim, 1f);
        if (displayAnim > 0.995f) displayAnim = 1f;

        var window = client.getWindow();
        var bounds = getHudBounds(window.getGuiScaledWidth(), window.getGuiScaledHeight(), false);
        var player = client.player;
        updateStats(hp, player == null ? -1f : player.distanceTo(target));
        Card card = new Card(target.getName().getString(), hpText, distanceText,
                target instanceof Player p ? getSkin(p) : null, hpAnim, flash, effectColors(target.getActiveEffects()));
        Canvas canvas = event.getCanvas();
        canvas.save();
        try {
            canvas.scale(window.getGuiScale(), window.getGuiScale());
            drawHud(canvas, bounds, card, displayAnim);
        } finally {
            canvas.restore();
        }
    }

    @EventListener
    public void onAttack(AttackEvent event) {
        if (target != event.getTarget()) {
            lastHp = -1f;
            damageFlashUntil = 0L;
        }
        target = event.getTarget();
        lastSeenTime = Util.getMillis();
    }

    private void updateStats(float hp, float distance) {
        int hpTenths = Math.round(hp * 10f);
        if (displayedHpTenths != hpTenths) {
            displayedHpTenths = hpTenths;
            hpText = formatTenths(hpTenths, " HP");
        }
        int distanceTenths = distance < 0f ? -1 : Math.round(distance * 10f);
        if (displayedDistanceTenths != distanceTenths) {
            displayedDistanceTenths = distanceTenths;
            distanceText = distanceTenths == -1 ? "" : formatTenths(distanceTenths, " m");
        }
    }

    private static String formatTenths(int tenths, String unit) {
        return tenths / 10 + "." + tenths % 10 + unit;
    }

    private static void drawHud(Canvas canvas, HudPlacement.Bounds bounds, Card card, float reveal) {
        if (bounds.width() <= 0f || bounds.height() <= 0f) return;
        FontManager fonts = FontManager.INSTANCE;
        if (!fonts.isInitialized()) fonts.init();
        Font nameFont = fonts.getTextFont(12f);
        Font statsFont = fonts.getTextFont(10f);
        canvas.save();
        try (var paint = new Paint().setAntiAlias(true)) {
            canvas.translate(bounds.x() + bounds.width() * (1f - reveal) / 2f,
                    bounds.y() + bounds.height() * (1f - reveal) / 2f);
            canvas.scale(bounds.width() / HUD_WIDTH * reveal, bounds.height() / HUD_HEIGHT * reveal);
            canvas.drawRRect(CARD, paint.setColor(HudStyle.BACKGROUND));
            canvas.drawRRect(ACCENT, paint.setColor(HudStyle.ACCENT));
            drawHead(canvas, paint, card.head());

            canvas.drawString(fitName(card.name(), nameFont), CONTENT_LEFT, 14f, nameFont,
                    paint.setColor(HudStyle.TEXT_PRIMARY));
            paint.setColor(HudStyle.TEXT_MUTED);
            canvas.drawString(card.hp(), CONTENT_LEFT, 25f, statsFont, paint);
            float distanceX = CONTENT_RIGHT - statsFont.measureTextWidth(card.distance());
            if (!card.distance().isEmpty() && distanceX >= CONTENT_LEFT + statsFont.measureTextWidth(card.hp()) + 4f) {
                canvas.drawString(card.distance(), distanceX, 25f, statsFont, paint);
            }
            drawHealthBar(canvas, paint, card);
        } finally {
            canvas.restore();
        }
    }

    private static String fitName(String name, Font font) {
        float width = CONTENT_RIGHT - CONTENT_LEFT;
        if (font.measureTextWidth(name) <= width) return name;
        // Search by code point to keep surrogate pairs intact in truncated names.
        int low = 0, high = name.codePointCount(0, name.length());
        while (low < high) {
            int mid = (low + high + 1) / 2;
            String prefix = name.substring(0, name.offsetByCodePoints(0, mid));
            if (font.measureTextWidth(prefix + "…") <= width) low = mid;
            else high = mid - 1;
        }
        return name.substring(0, name.offsetByCodePoints(0, low)) + "…";
    }

    private static int[] effectColors(Collection<MobEffectInstance> effects) {
        if (effects.isEmpty()) return NO_EFFECTS;
        int[] colors = new int[Math.min(effects.size(), MAX_EFFECTS)];
        int i = 0;
        for (MobEffectInstance effect : effects) {
            colors[i++] = 0xFF000000 | effect.getEffect().value().getColor();
            if (i == colors.length) break;
        }
        return colors;
    }

    private static void drawHealthBar(Canvas canvas, Paint paint, Card card) {
        float effectsWidth = card.effects().length * EFFECT_STEP;
        float barWidth = CONTENT_RIGHT - CONTENT_LEFT - (effectsWidth == 0f ? 0f : effectsWidth + 4f);
        canvas.drawRRect(RRect.makeXYWH(CONTENT_LEFT, 29f, barWidth, 3f, 1.5f), paint.setColor(BAR_TRACK));
        float fillWidth = barWidth * card.hpFraction();
        if (fillWidth > 0f) {
            // Skija gives its first color the supplied weight.
            canvas.drawRRect(RRect.makeXYWH(CONTENT_LEFT, 29f, fillWidth, 3f, 1.5f),
                    paint.setColor(Color.makeLerp(BAR_DAMAGE, BAR_FILL, card.damageFlash())));
        }
        float x = CONTENT_RIGHT - effectsWidth + 2f;
        for (int effect : card.effects()) {
            canvas.drawRRect(RRect.makeXYWH(x, 29.5f, 4f, 2f, 1f),
                    paint.setColor(Color.makeLerp(effect, HudStyle.TEXT_MUTED, 0.55f)));
            x += EFFECT_STEP;
        }
    }

    private static void drawHead(Canvas canvas, Paint paint, Image img) {
        canvas.drawRRect(HEAD, paint.setColor(HEAD_FRAME));
        canvas.drawRRect(FACE, paint.setColor(HEAD_BACKGROUND));
        if (img == null) {
            paint.setColor(HEAD_SYMBOL);
            canvas.drawCircle(18f, 15f, 3.5f, paint);
            canvas.drawRRect(PLACEHOLDER_SHOULDERS, paint);
            return;
        }
        float ratio = img.getWidth() / 64.0f;
        canvas.save();
        try {
            canvas.clipRRect(FACE, ClipMode.INTERSECT, true);
            canvas.drawImageRect(img, Rect.makeXYWH(8 * ratio, 8 * ratio, 8 * ratio, 8 * ratio), FACE_RECT,
                    SamplingMode.DEFAULT, null, true);
            canvas.drawImageRect(img, Rect.makeXYWH(40 * ratio, 8 * ratio, 8 * ratio, 8 * ratio), FACE_RECT,
                    SamplingMode.DEFAULT, null, true);
        } finally {
            canvas.restore();
        }
    }

    private Image getSkin(Player player) {
        UUID id = player.getUUID();
        Image cached = headCache.get(id);
        if (cached != null) return cached;

        var future = client.getSkinManager().get(player.getGameProfile());
        if (!future.isDone() || future.isCompletedExceptionally()) return null;
        var skin = future.getNow(Optional.empty());
        if (skin.isEmpty()) return null;
        var texture = client.getTextureManager().getTexture(skin.get().body().texturePath());
        if (!(texture instanceof DynamicTexture dynamic)) return null;
        NativeImage pixels = dynamic.getPixels();
        if (pixels == null || pixels.getWidth() < 64 || pixels.getHeight() < pixels.getWidth() / 2) return null;

        Image image = nativeImageToSkijaImage(pixels);
        if (headCache.size() >= MAX_CACHED_HEADS) headCache.pollFirstEntry().getValue().close();
        headCache.put(id, image);
        return image;
    }

    public static Image nativeImageToSkijaImage(NativeImage nativeImage) {
        int[] pixels = nativeImage.getPixelsABGR();
        ByteBuffer bytes = ByteBuffer.allocate(pixels.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        bytes.asIntBuffer().put(pixels);
        ImageInfo info = new ImageInfo(
                nativeImage.getWidth(),
                nativeImage.getHeight(),
                ColorType.RGBA_8888,
                ColorAlphaType.UNPREMUL
        );
        return Image.makeRasterFromBytes(info, bytes.array(), nativeImage.getWidth() * 4L);
    }

    private void clearTarget() {
        target = null;
        lastHp = -1f;
        damageFlashUntil = 0L;
        displayAnim = 0f;
        headCache.values().forEach(Image::close);
        headCache.clear();
    }

    @Override
    protected void onDisable() {
        clearTarget();
        super.onDisable();
    }

    @Override
    public HudPlacement getHudPlacement() {
        return hudPlacement;
    }

    @Override
    public HudPlacement.Bounds getHudBounds(float viewportWidth, float viewportHeight, boolean preview) {
        float scale = Math.min(ClickGuiModule.getUiScale(), Math.min(viewportWidth / HUD_WIDTH, viewportHeight / HUD_HEIGHT));
        return hudPlacement.resolve(viewportWidth, viewportHeight, HUD_WIDTH * scale, HUD_HEIGHT * scale);
    }

    @Override
    public void renderHudPreview(Canvas canvas, HudPlacement.Bounds bounds) {
        drawHud(canvas, bounds, PREVIEW, 1f);
    }
}
