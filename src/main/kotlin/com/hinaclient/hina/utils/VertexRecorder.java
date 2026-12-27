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

package com.hinaclient.hina.utils;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Arrays;

/**
 * A {@link VertexConsumer} that records every vertex attribute instead of writing
 * them into a buffer. Used to capture the baked mesh of a static model once, so it
 * can be replayed later without re-walking the model part tree.
 *
 * <p>Vertices are expected to follow the vanilla model pattern: each vertex starts
 * with {@link #addVertex(float, float, float)} followed by attribute setters.
 * The recorded values are flattened per-vertex in replay order.</p>
 */
public class VertexRecorder implements VertexConsumer {
    private static final int VERTEX_STRIDE = 16; // x,y,z,r,g,b,a,u,v,lightU,lightV,overlayU,overlayV,nx,ny,nz

    private float[] data = new float[VERTEX_STRIDE * 64];
    private int size = 0;

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        ensureCapacity(VERTEX_STRIDE);
        data[size++] = x;
        data[size++] = y;
        data[size++] = z;
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        ensureCapacity(4);
        data[size++] = r;
        data[size++] = g;
        data[size++] = b;
        data[size++] = a;
        return this;
    }

    @Override
    public VertexConsumer setColor(int packed) {
        return setColor((packed >> 24) & 0xFF, (packed >> 16) & 0xFF, (packed >> 8) & 0xFF, packed & 0xFF);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        ensureCapacity(2);
        data[size++] = u;
        data[size++] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        ensureCapacity(2);
        data[size++] = u;
        data[size++] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        ensureCapacity(2);
        data[size++] = u;
        data[size++] = v;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        ensureCapacity(3);
        data[size++] = x;
        data[size++] = y;
        data[size++] = z;
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }

    private void ensureCapacity(int extra) {
        if (size + extra > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
    }

    /** Replays the recorded vertices into the given consumer (same call order). */
    public void replay(VertexConsumer consumer) {
        int i = 0;
        while (i < size) {
            consumer.addVertex(data[i++], data[i++], data[i++]);
            consumer.setColor((int) data[i++], (int) data[i++], (int) data[i++], (int) data[i++]);
            consumer.setUv(data[i++], data[i++]);
            consumer.setUv2((int) data[i++], (int) data[i++]);
            consumer.setUv1((int) data[i++], (int) data[i++]);
            consumer.setNormal(data[i++], data[i++], data[i++]);
        }
    }

    /** Returns a compact copy of the recorded vertex data. */
    public float[] toArray() {
        return Arrays.copyOf(data, size);
    }
}
