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

package com.hinaclient.hina.mixin.mixins;

import com.hinaclient.hina.module.impl.optimization.BlockOptimizer;
import com.hinaclient.hina.utils.VertexRecorder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

/**
 * Static mesh cache for chests (submit layer).
 *
 * <p>Vanilla re-bakes the whole model part tree (matrix transforms + vertex generation)
 * for every chest every frame, even when the chest is fully closed and the mesh cannot
 * have changed. For static submissions (lid closed, no crumbling) this mixin captures
 * the baked vertices once via a recording {@link VertexConsumer} and replays them on
 * every following frame, skipping the model part traversal entirely. The cache key
 * includes the world position (from the pose translation) and the light coordinates,
 * so lighting changes and block replacement invalidate correctly. Open / crumbling
 * chests keep using the vanilla path.</p>
 */
@Mixin(ModelFeatureRenderer.class)
public class ModelFeatureRendererMixin {
    @Shadow
    private PoseStack poseStack;

    @Unique
    private static final Map<hina$CacheKey, float[]> hina$meshCache = new HashMap<>();
    @Unique
    private static final int hina$CACHE_LIMIT = 8192;

    @Inject(method = "renderModel", at = @At("HEAD"), cancellable = true)
    private <S> void hina$staticMeshCache(SubmitNodeStorage.ModelSubmit<S> submit, RenderType renderType,
                                          VertexConsumer consumer, OutlineBufferSource outlineBufferSource,
                                          MultiBufferSource.BufferSource bufferSource, CallbackInfo ci) {
        if (!BlockOptimizer.shouldUseMeshCache()) return;
        // Static chest only: fully closed (open value 0) and not being broken.
        if (!(submit.model() instanceof ChestModel)) return;
        if (!(submit.state() instanceof Float f) || f != 0.0f) return;
        if (submit.crumblingOverlay() != null) return;

        // Mirror the vanilla pose handling so the stack stays balanced.
        poseStack.pushPose();
        poseStack.last().set(submit.pose());
        hina$renderCached(submit, consumer);
        poseStack.popPose();
        ci.cancel();
    }

    @Unique
    private <S> void hina$renderCached(SubmitNodeStorage.ModelSubmit<S> submit, VertexConsumer consumer) {
        Matrix4f matrix = submit.pose().pose();
        hina$CacheKey key = new hina$CacheKey(submit.model(), matrix.m30(), matrix.m31(), matrix.m32(), submit.lightCoords());
        float[] data = hina$meshCache.get(key);
        if (data == null) {
            VertexRecorder recorder = new VertexRecorder();
            submit.model().setupAnim(submit.state());
            submit.model().renderToBuffer(poseStack, recorder, submit.lightCoords(), submit.overlayCoords(), submit.tintedColor());
            data = recorder.toArray();
            if (hina$meshCache.size() >= hina$CACHE_LIMIT) {
                hina$meshCache.clear();
            }
            hina$meshCache.put(key, data);
        }

        // The recorded UVs are the raw model-space values (0-16); the atlas conversion
        // happens in sprite.wrap(), exactly like vanilla's renderModel does before
        // calling renderToBuffer.
        VertexConsumer target = submit.sprite() == null ? consumer : submit.sprite().wrap(consumer);
        int i = 0;
        while (i < data.length) {
            target.addVertex(data[i++], data[i++], data[i++]);
            target.setColor((int) data[i++], (int) data[i++], (int) data[i++], (int) data[i++]);
            target.setUv(data[i++], data[i++]);
            target.setUv2((int) data[i++], (int) data[i++]);
            target.setUv1((int) data[i++], (int) data[i++]);
            target.setNormal(data[i++], data[i++], data[i++]);
        }
    }

    @Unique
    private record hina$CacheKey(Model<?> model, float x, float y, float z, int light) {
    }
}
