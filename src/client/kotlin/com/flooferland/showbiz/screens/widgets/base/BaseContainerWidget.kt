package com.flooferland.showbiz.screens.widgets.base

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component

// TODO: Should check out AbstractContainerWidget

/**
 * Minecraft has no nice containers.. Not any ones that don't depend on some sort of layout (ex: specifically being horizontal)
 * This is just a clean class for doing all that acting as an empty container.
 */
open class BaseContainerWidget(x: Int, y: Int, width: Int, height: Int) : AbstractWidget(x, y, width, height, Component.empty()) {
    private val children = mutableListOf<AbstractWidget>()
    private fun canInteract() = active && visible

    protected val minecraft get() = Minecraft.getInstance()!!
    protected val font get() = minecraft.font!!

    open fun updatePosition() {}

    override fun setX(x: Int) {
        super.setX(x)
        updatePosition()
    }
    override fun setY(y: Int) {
        super.setY(y)
        updatePosition()
    }

    //region Inherited
    protected fun clearWidgets() {
        children.clear()
    }
    protected fun addWidget(widget: AbstractWidget) {
        children += widget
    }
    //endregion

    //region Overrides for children
    override fun isMouseOver(mouseX: Double, mouseY: Double): Boolean {
        if (!canInteract()) return false
        return children.any { it.isMouseOver(mouseX, mouseY) }
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        if (!canInteract()) return
        children.forEach { it.mouseMoved(mouseX, mouseY) }
    }
    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (!canInteract()) return false
        return children.any { it.mouseClicked(mouseX, mouseY, button) }
    }
    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (!canInteract()) return false
        return children.any { it.mouseReleased(mouseX, mouseY, button) }
    }
    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (!canInteract()) return false
        return children.any { it.mouseDragged(mouseX, mouseY, button, dragX, dragY) }
    }
    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (!canInteract()) return false
        val selected = children.firstOrNull() { it.isMouseOver(mouseX, mouseY) } ?: return false
        return selected.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (!canInteract()) return false
        return children.any { it.keyPressed(keyCode, scanCode, modifiers) }
    }
    override fun keyReleased(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (!canInteract()) return false
        return children.any { it.keyReleased(keyCode, scanCode, modifiers) }
    }
    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        if (!canInteract()) return false
        return children.any { it.charTyped(codePoint, modifiers) }
    }

    override fun isFocused(): Boolean {
        return super.isFocused() || children.any { it.isFocused }
    }
    override fun isHoveredOrFocused(): Boolean {
        return super.isHoveredOrFocused() || children.any { it.isHoveredOrFocused }
    }
    //endregion

    override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        children.forEach { it.render(guiGraphics, mouseX, mouseY, partialTick) }
    }

    override fun updateWidgetNarration(output: NarrationElementOutput) {

    }
}