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

package com.hinaclient.hina.module.impl.hacks;

import com.hinaclient.hina.MioHr;
import com.hinaclient.hina.module.Category;
import com.hinaclient.hina.module.Module;
import com.hinaclient.hina.setting.BooleanSetting;
import com.hinaclient.hina.setting.NumberSetting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Local command autocomplete for item / component names in the chat box.
 *
 * <p>Vanilla suggestions are prefix-only and come from the server; this module matches
 * against the locally synced registries with fuzzy (substring, underscore-insensitive)
 * matching, so partial or sloppy input like "give suoomm" completes to the matching item.
 * Component names (e.g. after {@code diamond_sword[}) are completed from the
 * DATA_COMPONENT_TYPE registry as well.</p>
 */
public class NbtComplete extends Module {
    private static List<String> itemIds;
    private static List<String> componentIds;

    private final BooleanSetting fuzzy = new BooleanSetting("Fuzzy", true);
    private final BooleanSetting showList = new BooleanSetting("Show List", true);
    private final NumberSetting maxResults = new NumberSetting("Max Results", 8.0, 1.0, 20.0, 1.0);

    public NbtComplete() {
        super("NbtComplete", Category.HACKS);
        addSetting(fuzzy);
        addSetting(showList);
        addSetting(maxResults);
    }

    public static boolean shouldSuggest() {
        NbtComplete module = getModule();
        return module != null && module.isEnabled();
    }

    public static boolean isFuzzy() {
        NbtComplete module = getModule();
        return module == null || module.fuzzy.getValue();
    }

    public static boolean shouldShowList() {
        NbtComplete module = getModule();
        return module != null && module.showList.getValue();
    }

    public static int getMaxResults() {
        NbtComplete module = getModule();
        return module == null ? 8 : module.maxResults.getValue().intValue();
    }

    /**
     * Returns completions for the given token. The token may contain a component part
     * after {@code [}, in which case component names are completed instead of item ids.
     */
    public static List<String> getSuggestions(String token) {
        int max = getMaxResults();
        int bracket = token.indexOf('[');
        String itemPart = bracket == -1 ? token : token.substring(0, bracket);
        String compPart = bracket == -1 ? "" : token.substring(bracket + 1);

        if (!compPart.isEmpty()) {
            if (compPart.indexOf('=') != -1) return List.of(); // typing a value, no completion
            return match(componentIds(), compPart, max);
        }
        if (bracket != -1) {
            return match(componentIds(), "", max); // "item[" - complete component names
        }
        return match(itemIds(), itemPart, max);
    }

    private static List<String> match(List<String> ids, String query, int max) {
        String q = normalize(query);
        List<String> prefix = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        for (String id : ids) {
            String n = normalize(id);
            if (n.startsWith(q)) {
                prefix.add(id);
                if (prefix.size() >= max) break;
            } else if (isFuzzy() && n.contains(q)) {
                contains.add(id);
            }
        }
        List<String> result = new ArrayList<>(prefix);
        for (String id : contains) {
            if (result.size() >= max) break;
            result.add(id);
        }
        return result;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace("_", "");
    }

    private static List<String> itemIds() {
        if (itemIds == null) {
            itemIds = new ArrayList<>();
            for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
                itemIds.add(id.toString());
            }
        }
        return itemIds;
    }

    private static List<String> componentIds() {
        if (componentIds == null) {
            componentIds = new ArrayList<>();
            for (Identifier id : BuiltInRegistries.DATA_COMPONENT_TYPE.keySet()) {
                componentIds.add(id.toString());
            }
        }
        return componentIds;
    }

    private static NbtComplete getModule() {
        return (NbtComplete) MioHr.getINSTANCE().moduleManager.getModuleByName("NbtComplete");
    }
}
