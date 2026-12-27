package com.hinaclient.hina.ui.clickgui;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.RuntimeEffect;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Draws the independent category surfaces. Reuse one renderer on the render thread. */
public final class LiquidGlassRenderer implements AutoCloseable {
    private static final System.Logger LOGGER = System.getLogger(LiquidGlassRenderer.class.getName());
    private static final float HALO = 9f;
    private static final float RADIUS = 12f;

    private static final String GLASS = """
            uniform float4 box;    // center.xy, half size.zw, in GUI units
            uniform float2 motion; // elapsed seconds, card phase in radians

            half4 main(float2 xy) {
                float2 p = xy - box.xy;
                float t = motion.x;
                float phase = motion.y;
                float2 swell = sin(p.yx * float2(0.112, 0.082) + t * float2(0.72, -0.65)
                                   + phase * float2(1.0, 1.15));
                float2 ripple = sin(p.yx * float2(0.061, 0.143) + t * float2(-0.53, 0.75)
                                    + phase * float2(1.0, -0.75) + float2(1.8, 0.4));

                // Warp the rounded-box distance itself so the coverage and rim both undulate.
                float2 q = abs(p + swell * float2(2.1, 1.5) + ripple * float2(1.05, 0.8)) - box.zw;
                float radius = min(12.0, min(box.z, box.w) * 0.5);
                q += radius;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
                if (d >= 5.65) return half4(0.0);

                float top = clamp(0.5 - p.y / (2.0 * box.w), 0.0, 1.0);
                float film = 0.5 + 0.5 * sin(dot(p, float2(0.045, 0.026)) + 0.72 * swell.x
                                             - 0.37 * t + 0.8 * phase);
                float wash = film * film * (0.54 + 0.46 * top);
                float3 base = float3(0.061, 0.070, 0.088) + wash * float3(0.036, 0.038, 0.046)
                              + top * float3(0.023, 0.025, 0.029);
                float cover = 1.0 - smoothstep(-0.55, 0.55, d);
                float alpha = cover * 0.91;
                if (d < -13.0) return half4(base * alpha, alpha);

                // Two counter-traveling waves produce isolated, slowly migrating silver patches.
                float a = 0.5 + 0.5 * sin(dot(p, float2(0.069, 0.061)) - 0.97 * t + 0.73 * phase);
                float b = 0.5 + 0.5 * sin(dot(p, float2(-0.024, 0.103)) + 0.74 * t - 1.29 * phase);
                float glint = max(smoothstep(0.63, 0.99, a) * (0.48 + 0.52 * b),
                                  0.54 * smoothstep(0.73, 1.0, b));
                float band = d + 3.0 + 1.25 * swell.x + 0.85 * ripple.y;
                float mist = 1.0 - smoothstep(0.3, 6.2, abs(band));
                float core = 1.0 - smoothstep(0.05, 1.8, abs(band + 0.95));
                float edge = 1.0 - smoothstep(0.15, 2.45, abs(d + 0.35));
                float shine = glint * (0.45 * mist + 0.45 * core + 0.11 * edge) + 0.032 * edge;
                float3 tint = mix(base, float3(0.88, 0.91, 0.96), clamp(shine, 0.0, 1.0));

                float outside = (1.0 - cover) * (1.0 - smoothstep(0.35, 5.65, d));
                float shadow = outside * 0.31;
                float scatter = outside * glint * 0.13 * (1.0 - smoothstep(0.0, 3.4, d));
                // RuntimeEffect expects premultiplied color; the near-black falloff is a local shadow.
                return half4(tint * alpha + float3(0.012, 0.016, 0.023) * shadow
                             + float3(0.70, 0.75, 0.82) * scatter, alpha + shadow + scatter);
            }
            """;

    // Skija 0.119 delivers uniforms as packed native-order floats. Reuse the scratch buffer.
    private final ByteBuffer uniforms = ByteBuffer.allocate(6 * Float.BYTES).order(ByteOrder.nativeOrder());
    private final Paint staticShadow = new Paint().setAntiAlias(true).setColor(0x49070A10);
    private final Paint staticFill = new Paint().setAntiAlias(true).setColor(0xE615181F);
    private final Paint staticRim = new Paint().setAntiAlias(true).setColor(0x30D8E1EC)
            .setStroke(true).setStrokeWidth(0.8f);

    private RuntimeEffect effect;
    private Paint animatedPaint;
    private boolean shaderFailed;
    private boolean closed;

    public LiquidGlassRenderer() {
    }

    /** Draws a card at {@code bounds} on a canvas already scaled to GUI units. */
    public void draw(Canvas canvas, Rect bounds, float seconds, float phase, boolean animated) {
        if (closed || bounds.isEmpty()) return;
        if (animated && !shaderFailed && Float.isFinite(seconds) && Float.isFinite(phase)) {
            try {
                drawAnimated(canvas, bounds, seconds, phase);
                return;
            } catch (RuntimeException | LinkageError failure) {
                shaderFailed = true;
                releaseAnimation();
                LOGGER.log(System.Logger.Level.WARNING, "Liquid glass shader disabled; using static cards", failure);
            }
        }
        drawStatic(canvas, bounds);
    }

    private void drawAnimated(Canvas canvas, Rect bounds, float seconds, float phase) {
        if (effect == null) {
            effect = RuntimeEffect.makeForShader(GLASS);
            animatedPaint = new Paint();
        }

        float halfWidth = bounds.getWidth() * 0.5f;
        float halfHeight = bounds.getHeight() * 0.5f;
        uniforms.clear();
        uniforms.putFloat(bounds.getLeft() + halfWidth).putFloat(bounds.getTop() + halfHeight)
                .putFloat(halfWidth).putFloat(halfHeight).putFloat(seconds).putFloat(phase);

        Rect region = bounds.inflate(HALO);
        try (Data data = Data.makeFromBytes(uniforms.array());
             Shader shader = effect.makeShader(data, null, null)) {
            animatedPaint.setShader(shader);
            canvas.save();
            try {
                canvas.clipRect(region);
                canvas.drawRect(region, animatedPaint);
            } finally {
                canvas.restore();
            }
        }
    }

    private void drawStatic(Canvas canvas, Rect bounds) {
        float radius = Math.min(RADIUS, Math.min(bounds.getWidth(), bounds.getHeight()) * 0.25f);
        RRect card = bounds.withRadii(radius);
        canvas.drawRRect(bounds.inflate(0.7f).offset(0f, 1.5f).withRadii(radius + 0.7f), staticShadow);
        canvas.drawRRect(card, staticFill);
        canvas.drawRRect(card, staticRim);
    }

    private void releaseAnimation() {
        if (animatedPaint != null) {
            animatedPaint.close();
            animatedPaint = null;
        }
        if (effect != null) {
            effect.close();
            effect = null;
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        releaseAnimation();
        staticRim.close();
        staticFill.close();
        staticShadow.close();
    }
}
