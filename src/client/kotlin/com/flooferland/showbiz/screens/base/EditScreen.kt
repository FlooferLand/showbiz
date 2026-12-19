package com.flooferland.showbiz.screens.base

import com.flooferland.showbiz.types.EditScreenMenu
import com.flooferland.showbiz.utils.Extensions.literal
import com.mojang.blaze3d.systems.RenderSystem
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.StringWidget
import net.minecraft.client.gui.layouts.LayoutSettings
import net.minecraft.client.gui.layouts.LinearLayout
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.player.Inventory
import kotlin.math.roundToInt

// TODO: This system makes it so screens trying to hide a widget end up still displaying the name/label text.. which is a problem

abstract class EditScreen<M, P: EditScreenMenu.EditScreenPacketPayload>(open val editMenu: M, inventory: Inventory, title: Component) : Screen(title), MenuAccess<M> where M: EditScreenMenu<P> {
    data class WidgetInfo(val name: String?, val widget: AbstractWidget, val settings: (LayoutSettings) -> LayoutSettings = { it }) {
        constructor(widget: AbstractWidget) : this(widget.message.string, widget)
    }

    abstract val background: ResourceLocation

    /** Adds custom widgets to the autoui widget list */
    open fun addWidgets(widgets: MutableList<WidgetInfo>) = Unit

    /** Saves data to the menu's close packet. Called right before closing the screen */
    abstract fun saveCustom(data: P)

    val texSize = 256
    val contentWidth get() = size - 220
    val size get() = (texSize * 1.5).roundToInt()
    val textureX get() = (width / 2) - (size / 2)
    val textureY get() = (height / 2) - (size / 2)

    override fun getMenu() = editMenu
    override fun isPauseScreen() = false

    override fun init() {
        super.init()
        buildUi()
    }

    override fun resize(minecraft: Minecraft, width: Int, height: Int) {
        super.resize(minecraft, width, height)
        clearWidgets()
        init()
    }

    open fun buildUi() {
        val widgets = mutableListOf<WidgetInfo>()
        addWidgets(widgets)

        val layout = LinearLayout.vertical().spacing(0)
        layout.defaultCellSetting().alignHorizontallyLeft()

        // Placing the UI
        widgets.firstOrNull()?.widget?.isFocused = true
        for (entry in widgets) {
            val (name, widget) = entry
            if (name != null) {
                val nameWidget = StringWidget(contentWidth, font.lineHeight, name.literal, font).alignLeft()
                layout.addChild(nameWidget)
            }
            widget.width = widget.width.coerceAtMost(contentWidth)
            layout.addChild(widget, LayoutSettings.defaults().paddingBottom(5).let { entry.settings.invoke(it) })
        }

        layout.arrangeElements()
        val x = textureX + (size / 2)
        val y = textureY + (size * 0.2f).toInt() + font.lineHeight * 2
        layout.setPosition(x - (layout.width / 2), y)
        layout.visitWidgets(this::addRenderableWidget)
    }

    override fun onClose() {
        super.onClose()

        saveCustom(menu.data)
        ClientPlayNetworking.send(menu.data)
    }

    override fun renderBackground(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        RenderSystem.defaultBlendFunc()
        guiGraphics.setColor(1f, 1f, 1f, 1f)
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick)

        RenderSystem.enableBlend()
        guiGraphics.setColor(0.5f, 0.5f, 0.5f, 0.9f)
        guiGraphics.blit(background, textureX, textureY, 0f, 0f, size, size, size, size)

        RenderSystem.defaultBlendFunc()
        guiGraphics.setColor(1f, 1f, 1f, 1f)
    }
}