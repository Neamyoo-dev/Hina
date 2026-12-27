package com.hinaclient.hina.ui

import com.hinaclient.hina.MioHr
import com.hinaclient.hina.event.EventBus
import com.hinaclient.hina.event.EventListener
import com.hinaclient.hina.event.skia.EventSkiaDrawScene
import com.hinaclient.hina.mixin.mixins.accessors.MinecraftAccessor
import com.hinaclient.hina.ui.clickgui.Panel
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW

class ClickGuiScreen : Screen(Component.literal("ClickGUI")) {
    private var panel: Panel? = null
    private var guiMouseX = 0
    private var guiMouseY = 0

    override fun init() {
        super.init()
        EventBus.INSTANCE.unregister(this)
        EventBus.INSTANCE.register(this)
        if (panel == null) {
            panel = Panel()
        }
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        guiMouseX = mouseX
        guiMouseY = mouseY
    }

    @EventListener
    fun onSkiaRender(event: EventSkiaDrawScene) {
        if (this.minecraft.screen !== this) {
            releasePanel()
            return
        }

        val activePanel = panel ?: return
        AnimationUtils.tick()
        val window = minecraft.window
        activePanel.render(event.canvas, guiMouseX, guiMouseY, window.guiScaledWidth, window.guiScaledHeight,
            window.guiScale.toFloat())
    }

    override fun mouseClicked(event: MouseButtonEvent, bl: Boolean): Boolean {
        val activePanel = panel ?: return super.mouseClicked(event, bl)
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (activePanel.isCloseAction(event.x(), event.y())) {
                closeGui()
                return true
            }
            if (activePanel.isHudAction(event.x(), event.y())) {
                closeGui()
                minecraft.setScreen(EditScreen())
                return true
            }
        }
        return activePanel.mouseClicked(event.x(), event.y(), event.button())
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        panel?.mouseReleased(event.button())
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        return panel?.mouseScrolled(mouseX, mouseY, scrollY) ?: false
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val handled = panel?.handleKeyPress(event.key(), event.hasControlDown()) ?: false
        if (handled) return true
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            closeGui()
            return true
        }
        return super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        val handled = panel?.handleCharTyped(event.codepointAsString()) ?: false
        if (handled) return true
        return super.charTyped(event)
    }

    override fun onClose() {
        closeGui()
    }

    fun closeGui() {
        releasePanel()
        if (minecraft.screen === this) (minecraft as MinecraftAccessor).`miohr$setScreenDirect`(null)
        val clickGuiModule = MioHr.INSTANCE.moduleManager.clickGuiModule
        if (clickGuiModule.isEnabled) clickGuiModule.isEnabled = false
    }

    override fun removed() {
        releasePanel()
        super.removed()
    }

    private fun releasePanel() {
        EventBus.INSTANCE.unregister(this)
        panel?.close()
        panel = null
    }
}
