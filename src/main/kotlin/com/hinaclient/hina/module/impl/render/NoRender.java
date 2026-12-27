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
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.setting.BooleanSetting;

/**
 * Removes annoying screen effects. In 1.21.11 the blindness and darkness effects are
 * rendered as fog environments (BlindnessFogEnvironment / DarknessFogEnvironment) plus
 * a light dimming for darkness (LightTexture).
 */
public class NoRender extends Module {
    private final BooleanSetting darkness = new BooleanSetting("Darkness", true);
    private final BooleanSetting blindness = new BooleanSetting("Blindness", true);
    private final BooleanSetting fire = new BooleanSetting("Fire", false);
    private final BooleanSetting water = new BooleanSetting("Water", false);
    private final BooleanSetting vignette = new BooleanSetting("Vignette", false);
    private final BooleanSetting pumpkin = new BooleanSetting("Pumpkin", false);
    private final BooleanSetting sleep = new BooleanSetting("Sleep Overlay", false);

    public NoRender() {
        super("NoRender", Category.RENDER);
        addSetting(darkness);
        addSetting(blindness);
        addSetting(fire);
        addSetting(water);
        addSetting(vignette);
        addSetting(pumpkin);
        addSetting(sleep);
    }

    public static boolean shouldRemoveDarkness() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.darkness.getValue();
    }

    public static boolean shouldRemoveBlindness() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.blindness.getValue();
    }

    public static boolean shouldRemoveFire() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.fire.getValue();
    }

    public static boolean shouldRemoveWater() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.water.getValue();
    }

    public static boolean shouldRemoveVignette() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.vignette.getValue();
    }

    public static boolean shouldRemovePumpkin() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.pumpkin.getValue();
    }

    public static boolean shouldRemoveSleep() {
        NoRender module = getModule();
        return module != null && module.isEnabled() && module.sleep.getValue();
    }

    private static NoRender getModule() {
        return (NoRender) MioHr.getINSTANCE().moduleManager.getModuleByName("NoRender");
    }
}
