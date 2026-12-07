package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.types.BitChartStore
import com.flooferland.showbiz.types.ShowFileInfo
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.yellow
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.*
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.CommonColors

/** Lists shw files mainly for [com.flooferland.showbiz.screens.ReelManagerScreen] (or anything that requires a show file listing) */
class ShowFileListWidget(x: Int, y: Int, width: Int, height: Int) : ContainerObjectSelectionList<ShowFileListWidget.FileEntry>(Minecraft.getInstance(), width, height, y, 15) {
    init {
        setPosition(x, y)
    }

    override fun renderListBackground(guiGraphics: GuiGraphics) {
        super.renderListBackground(guiGraphics)
    }

    override fun renderListSeparators(guiGraphics: GuiGraphics) {

    }

    override fun getScrollbarPosition(): Int {
        return x + width - 5
    }

    override fun getRowWidth(): Int {
        return width - 70
    }

    public fun setSelected(filename: String) {
        for (child in children()) {
            child.button.active = (child.file.id != filename)
        }
    }

    public fun setFiles(files: Collection<ShowFileInfo>, click: (ShowFileInfo) -> Unit) {
        clearEntries()
        files.forEach { addEntry(FileEntry(it) { click(it) }) }
        scrollAmount = 0.0
    }

    class FileButton(width: Int, height: Int, message: Component, onPress: OnPress) : Button(0, 0, width, height, message, onPress, DEFAULT_NARRATION) {
        var sprites: WidgetSprites = WidgetSprites(
            ResourceLocation.withDefaultNamespace("widget/button"),
            ResourceLocation.withDefaultNamespace("widget/button_disabled"),
            ResourceLocation.withDefaultNamespace("widget/button_highlighted")
        )
        override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
            val minecraft = Minecraft.getInstance()
            RenderSystem.enableBlend()
            RenderSystem.enableDepthTest()

            guiGraphics.setColor(0.4f, 0.4f, 0.4f, 0.9f)
            guiGraphics.blitSprite(sprites.get(active, isHoveredOrFocused()), x, y, width, height)

            guiGraphics.setColor(1.0f, 1.0f, 1.0f, 1.0f)
            guiGraphics.drawString(minecraft.font, message, x + 5, y + ((height - 6) / 2), CommonColors.WHITE)
        }
    }

    inner class FileEntry(val file: ShowFileInfo, val click: () -> Unit) : Entry<FileEntry>() {
        val font = Minecraft.getInstance().font!!
        val name = file.id.substringBeforeLast('.')
        val ext = file.id.substringAfterLast('.')

        val button = FileButton(width - 80, itemHeight, Component.literal(name))
            { setSelected(file.id); click() }
            .also { it.tooltip = Tooltip.create(Component.literal(file.id)) }

        val extLabel = StringWidget(Component.empty(), font)
            .also {
                val color = Showbiz.charts.getColorExt(ext)
                val unknown = if (Showbiz.charts.extensionToId[ext] == null) Component.literal("?").withStyle(ChatFormatting.DARK_GRAY) else Component.empty()
                it.message = Component.literal(ext.firstOrNull()?.toString() ?: "").withColor(color).append(unknown)
                it.tooltip = Tooltip.create(Component.literal(ext).withColor(color).append(unknown))
            }
            .alignRight()!!

        val videoLabel = StringWidget(Component.empty(), font)
            .also {
                val color = 0xFF24D3F9.toInt()
                it.message = Component.literal("V").withColor(color)
                it.tooltip = Tooltip.create(if (ext in BitChartStore.verityExt) "Has a verity".literal.yellow else "Has a video".literal.withColor(color))
            }
            .alignRight()!!

        override fun render(guiGraphics: GuiGraphics, index: Int, top: Int, left: Int, width: Int, height: Int, mouseX: Int, mouseY: Int, hovering: Boolean, partialTick: Float) {
            button.x = left + (width - button.width) / 2
            button.y = top
            button.render(guiGraphics, mouseX, mouseY, partialTick)

            with(extLabel) {
                this.width = font.width(message) * 2
                this.height = font.lineHeight
                x = button.x - this.width - 4
                y = button.y + (font.lineHeight / 2)
                render(guiGraphics, mouseX, mouseY, partialTick)
            }

            with(videoLabel) {
                this.width = font.width(message) * 2
                this.height = font.lineHeight
                x = button.x + button.width
                y = button.y + (font.lineHeight / 2)
                if (file.hasVideo) render(guiGraphics, mouseX, mouseY, partialTick)
            }
        }

        override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int) =
            this.button.mouseClicked(mouseX, mouseY, button)

        override fun children() = listOf(button)
        override fun narratables() = listOf(button)

        override fun setFocused(focused: Boolean) { button.isFocused = focused }
        override fun isFocused() = button.isFocused
    }
}