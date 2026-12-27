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

package com.hinaclient.hina.module;

import com.hinaclient.hina.skia.font.Icon;

public enum Category {
    HACKS("Hacks", Icon.SKULL),
    RENDER("Render", Icon.IMAGE),
    /**
     * Game experience: performance optimizations (BlockOptimizer) and input-boundary
     * protection (AntiCrash). Both serve one goal - a smoother, safer client.
     */
    OPTIMIZATION("Optimization", Icon.SPEED);

    private final String name;
    private final String icon;

    Category(String name, String icon) {
        this.name = name;
        this.icon = icon;
    }

    public String getName() {
        return name;
    }

    public String getIcon() {
        return icon;
    }
}