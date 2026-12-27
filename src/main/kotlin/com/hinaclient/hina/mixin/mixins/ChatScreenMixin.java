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

import com.hinaclient.hina.mixin.mixins.accessors.ChatScreenAccessor;
import com.hinaclient.hina.mixin.mixins.accessors.EditBoxAccessor;
import com.hinaclient.hina.module.impl.hacks.NbtComplete;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds local fuzzy autocomplete for item / component names to the chat box:
 * a suggestion panel above the input (refreshed on every render) and Tab cycling.
 */
@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Unique
    private static final List<String> hina$suggestions = new ArrayList<>();
    @Unique
    private static int hina$suggestionIndex = 0;
    @Unique
    private static String hina$lastToken = "";

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void hina$onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!NbtComplete.shouldSuggest() || event.key() != GLFW.GLFW_KEY_TAB) return;
        ChatScreen screen = (ChatScreen) (Object) this;
        if (hina$cycleSuggestion(screen)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void hina$renderSuggestions(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!NbtComplete.shouldSuggest()) return;
        ChatScreen screen = (ChatScreen) (Object) this;
        EditBox input = ((ChatScreenAccessor) screen).getInput();

        String token = hina$currentToken(input);
        if (!token.equals(hina$lastToken)) {
            hina$lastToken = token;
            hina$suggestionIndex = 0;
            hina$suggestions.clear();
            if (!token.isEmpty()) {
                hina$suggestions.addAll(NbtComplete.getSuggestions(token));
            }
        }
        if (!NbtComplete.shouldShowList() || hina$suggestions.isEmpty()) return;

        Font font = Minecraft.getInstance().font;
        int x = input.getX();
        int y = input.getY() - 12 - hina$suggestions.size() * 12;
        guiGraphics.fill(x, y, x + 230, y + hina$suggestions.size() * 12 + 4, 0xCC000000);
        for (int i = 0; i < hina$suggestions.size(); i++) {
            int color = i == hina$suggestionIndex ? 0xFFFFFF : 0xB0B0B0;
            guiGraphics.drawString(font, hina$suggestions.get(i), x + 3, y + 3 + i * 12, color);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void hina$onMouseClicked(MouseButtonEvent event, boolean bl, CallbackInfoReturnable<Boolean> cir) {
        if (!NbtComplete.shouldSuggest() || hina$suggestions.isEmpty()) return;
        ChatScreen screen = (ChatScreen) (Object) this;
        EditBox input = ((ChatScreenAccessor) screen).getInput();
        int x = input.getX();
        int y = input.getY() - 12 - hina$suggestions.size() * 12;
        if (event.x() >= x && event.x() <= x + 230 && event.y() >= y && event.y() <= y + hina$suggestions.size() * 12 + 4) {
            int index = (int) ((event.y() - y - 3) / 12);
            if (index >= 0 && index < hina$suggestions.size()) {
                hina$suggestionIndex = index;
                hina$applySuggestion(screen);
                cir.setReturnValue(true);
            }
        }
    }

    @Unique
    private static String hina$currentToken(EditBox input) {
        String text = input.getValue();
        int cursor = ((EditBoxAccessor) input).getCursorPos();
        if (cursor <= 0 || cursor > text.length()) return "";
        String before = text.substring(0, cursor);
        int space = before.lastIndexOf(' ');
        String token = space == -1 ? before : before.substring(space + 1);
        if (token.isEmpty() || token.startsWith("/") || token.startsWith("@")) return "";
        return token;
    }

    @Unique
    private static boolean hina$cycleSuggestion(ChatScreen screen) {
        if (hina$suggestions.isEmpty()) return false;
        hina$suggestionIndex = (hina$suggestionIndex + 1) % hina$suggestions.size();
        hina$applySuggestion(screen);
        return true;
    }

    @Unique
    private static void hina$applySuggestion(ChatScreen screen) {
        EditBox input = ((ChatScreenAccessor) screen).getInput();
        String text = input.getValue();
        int cursor = ((EditBoxAccessor) input).getCursorPos();
        if (cursor > text.length()) return;
        String before = text.substring(0, cursor);
        int space = before.lastIndexOf(' ');
        String token = space == -1 ? before : before.substring(space + 1);
        String chosen = hina$suggestions.get(hina$suggestionIndex);

        // When completing a component name (after '['), keep the item part.
        int bracket = token.indexOf('[');
        String replacement = bracket == -1 ? chosen : token.substring(0, bracket + 1) + chosen;

        String newText = before.substring(0, space + 1) + replacement + text.substring(cursor);
        int newCursor = space + 1 + replacement.length();
        input.setValue(newText);
        input.moveCursor(newCursor - cursor, false);
    }
}
